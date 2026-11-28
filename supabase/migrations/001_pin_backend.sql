-- BRICH Performance Portal: secure PIN session backend
create extension if not exists pgcrypto;

create table if not exists public.portal_users (
  id uuid primary key default gen_random_uuid(),
  role text not null check (role in ('admin','collector','activator')),
  actor_id text not null,
  display_name text not null,
  pin_salt text not null,
  pin_hash text not null,
  active boolean not null default true,
  created_at timestamptz not null default now(),
  unique(role, actor_id)
);

create table if not exists public.portal_sessions (
  token_hash text primary key,
  user_id uuid not null references public.portal_users(id) on delete cascade,
  expires_at timestamptz not null,
  created_at timestamptz not null default now()
);

create table if not exists public.portal_state (
  id integer primary key check (id = 1),
  state jsonb not null,
  updated_at timestamptz not null default now()
);

alter table public.portal_users enable row level security;
alter table public.portal_sessions enable row level security;
alter table public.portal_state enable row level security;

-- No browser/anon/authenticated direct access. The Edge Function uses the
-- server-side service-role key and enforces the PIN session on every request.
revoke all on public.portal_users from anon, authenticated;
revoke all on public.portal_sessions from anon, authenticated;
revoke all on public.portal_state from anon, authenticated;
