-- Run once in Supabase SQL Editor.
create or replace function public.portal_jsonb_merge(target jsonb, incoming jsonb)
returns jsonb language plpgsql immutable as $$
declare k text; v jsonb; result jsonb; item jsonb; merged_array jsonb; found boolean;
begin
 if target is null then return incoming; end if;
 if incoming is null then return target; end if;
 if jsonb_typeof(target)='object' and jsonb_typeof(incoming)='object' then
  result:=target;
  for k,v in select key,value from jsonb_each(incoming) loop
   if result ? k then result:=jsonb_set(result,array[k],public.portal_jsonb_merge(result->k,v),true);
   else result:=jsonb_set(result,array[k],v,true); end if;
  end loop;
  return result;
 elsif jsonb_typeof(target)='array' and jsonb_typeof(incoming)='array' then
  if jsonb_array_length(incoming)=0 then return target; end if;
  if jsonb_typeof(incoming->0)='object' and (incoming->0) ? 'id' then
   merged_array:=target;
   for item in select value from jsonb_array_elements(incoming) loop
    select exists(select 1 from jsonb_array_elements(merged_array) as x(value) where value->>'id'=item->>'id') into found;
    if found then
     select coalesce(jsonb_agg(case when value->>'id'=item->>'id' then public.portal_jsonb_merge(value,item) else value end order by ord),'[]'::jsonb)
       into merged_array from jsonb_array_elements(merged_array) with ordinality as e(value,ord);
    else merged_array:=merged_array||jsonb_build_array(item); end if;
   end loop;
   return merged_array;
  end if;
  return incoming;
 end if;
 return incoming;
end; $$;

create or replace function public.merge_portal_state(p_data jsonb)
returns jsonb language plpgsql security definer set search_path=public as $$
declare result jsonb;
begin
 update public.portal_state set data=public.portal_jsonb_merge(data,p_data), updated_at=clock_timestamp()
 where id=1 returning jsonb_build_object('data',data,'updated_at',updated_at) into result;
 if result is null then
  insert into public.portal_state(id,data,updated_at) values(1,p_data,clock_timestamp())
  on conflict(id) do update set data=public.portal_jsonb_merge(public.portal_state.data,excluded.data),updated_at=clock_timestamp()
  returning jsonb_build_object('data',data,'updated_at',updated_at) into result;
 end if;
 return result;
end; $$;

grant execute on function public.merge_portal_state(jsonb) to anon, authenticated;
