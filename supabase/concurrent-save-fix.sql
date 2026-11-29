-- BRICH shared database: atomic concurrent-save merge
-- Run this entire script once in the Supabase SQL Editor.
-- Independent staff/activator records are merged by id; nested report/entry
-- objects are merged by key. The single-row UPSERT is atomic under concurrency.

create or replace function public.portal_jsonb_merge(target jsonb, incoming jsonb)
returns jsonb
language plpgsql
immutable
set search_path = public
as $$
declare
  k text;
  v jsonb;
  result jsonb;
  item jsonb;
  merged_array jsonb;
  found boolean;
begin
  if incoming is null then return target; end if;
  if target is null then return incoming; end if;

  if jsonb_typeof(target) = 'object' and jsonb_typeof(incoming) = 'object' then
    result := target;
    for k, v in select key, value from jsonb_each(incoming) loop
      if result ? k then
        result := jsonb_set(result, array[k], public.portal_jsonb_merge(result -> k, v), true);
      else
        result := jsonb_set(result, array[k], v, true);
      end if;
    end loop;
    return result;

  elsif jsonb_typeof(target) = 'array' and jsonb_typeof(incoming) = 'array' then
    -- Empty snapshots must not erase records created by another user.
    if jsonb_array_length(incoming) = 0 then return target; end if;

    -- Merge staff/activator arrays by stable id instead of replacing the array.
    if jsonb_typeof(incoming -> 0) = 'object' and (incoming -> 0) ? 'id' then
      merged_array := case when jsonb_typeof(target) = 'array' then target else '[]'::jsonb end;

      for item in select value from jsonb_array_elements(incoming) loop
        select exists (
          select 1
          from jsonb_array_elements(merged_array) as x(value)
          where value ->> 'id' = item ->> 'id'
        ) into found;

        if found then
          select coalesce(
            jsonb_agg(
              case
                when value ->> 'id' = item ->> 'id'
                  then public.portal_jsonb_merge(value, item)
                else value
              end order by ord
            ),
            '[]'::jsonb
          )
          into merged_array
          from jsonb_array_elements(merged_array) with ordinality as e(value, ord);
        else
          merged_array := merged_array || jsonb_build_array(item);
        end if;
      end loop;

      return merged_array;
    end if;

    -- For non-entity arrays (e.g. ordered settings), use the incoming value.
    return incoming;
  end if;

  return incoming;
end;
$$;

-- Enforce deletion tombstones after every merge. This prevents stale clients
-- from reintroducing deleted staff or activator profiles.
create or replace function public.portal_filter_deleted_profiles(p_data jsonb)
returns jsonb
language plpgsql
immutable
set search_path = public
as $function$
declare
  result jsonb := coalesce(p_data, '{}'::jsonb);
  filtered jsonb;
begin
  if jsonb_typeof(result -> 'staff') = 'array' then
    select coalesce(jsonb_agg(profile order by ord), '[]'::jsonb)
      into filtered
      from jsonb_array_elements(result -> 'staff') with ordinality as x(profile, ord)
     where coalesce(result -> '_deletedStaff' -> (profile ->> 'id'), 'false'::jsonb) <> 'true'::jsonb;
    result := jsonb_set(result, '{staff}', filtered, true);
  end if;

  if jsonb_typeof(result -> 'activators') = 'array' then
    select coalesce(jsonb_agg(profile order by ord), '[]'::jsonb)
      into filtered
      from jsonb_array_elements(result -> 'activators') with ordinality as x(profile, ord)
     where coalesce(result -> '_deletedActivators' -> (profile ->> 'id'), 'false'::jsonb) <> 'true'::jsonb;
    result := jsonb_set(result, '{activators}', filtered, true);
  end if;

  return result;
end;
$function$;

create or replace function public.merge_portal_state(p_data jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  result jsonb;
begin
  if p_data is null or jsonb_typeof(p_data) <> 'object' then
    raise exception 'p_data must be a JSON object';
  end if;

  -- PostgreSQL serializes conflicting updates to id=1. Each waiting request
  -- merges against the newest committed row, preventing lost updates when
  -- many devices submit at nearly the same time.
  insert into public.portal_state (id, data, updated_at)
  values (1, public.portal_filter_deleted_profiles(p_data), clock_timestamp())
  on conflict (id) do update
    set data = public.portal_filter_deleted_profiles(public.portal_jsonb_merge(public.portal_state.data, excluded.data)),
        updated_at = clock_timestamp()
  returning jsonb_build_object('data', data, 'updated_at', updated_at)
  into result;

  return result;
end;
$$;

revoke all on function public.merge_portal_state(jsonb) from public;
grant execute on function public.merge_portal_state(jsonb) to anon, authenticated;
