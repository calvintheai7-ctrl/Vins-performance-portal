-- BRICH portal maintenance: remove a duplicate permissive policy and
-- index the portal_sessions foreign key for faster user/session lookups.
-- The remaining policy keeps the existing shared-portal access behaviour.

drop policy if exists "Public portal access" on public.portal_state;

create index if not exists portal_sessions_user_id_idx
  on public.portal_sessions (user_id);
