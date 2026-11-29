-- BRICH: enforce profile deletion tombstones in the shared database.
-- Apply this migration AFTER concurrent-save-fix.sql has been installed.
-- It is safe to run more than once.

create or replace function public.portal_filter_deleted_profiles(p_data jsonb)
returns jsonb
language plpgsql
immutable
set search_path = public
as $$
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
$$;

create or replace function public.merge_portal_state(p_data jsonb)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  result jsonb;
begin
  if p_data is null or jsonb_typeof(p_data) <> 'object' then
    raise exception 'p_data must be a JSON object';
  end if;

  insert into public.portal_state (id, data, updated_at)
  values (1, public.portal_filter_deleted_profiles(p_data), clock_timestamp())
  on conflict (id) do update
    set data = public.portal_filter_deleted_profiles(
      public.portal_jsonb_merge(public.portal_state.data, excluded.data)
    ),
        updated_at = clock_timestamp()
  returning jsonb_build_object('data', data, 'updated_at', updated_at)
  into result;

  return result;
end;
$$;

revoke all on function public.merge_portal_state(jsonb) from public;
grant execute on function public.merge_portal_state(jsonb) to anon, authenticated;
