begin;
create schema if not exists vitaflow_private;
revoke all on schema vitaflow_private from public, anon, authenticated;
create table if not exists vitaflow_private.access (
  user_id uuid primary key references auth.users(id) on delete cascade,
  email text not null,
  status text not null default 'pending' check(status in ('pending','approved','revoked')),
  is_admin boolean not null default false,
  requested_at timestamptz not null default now(),
  changed_at timestamptz not null default now(),
  changed_by uuid references auth.users(id) on delete set null
);
alter table vitaflow_private.access enable row level security;
revoke all on vitaflow_private.access from public, anon, authenticated;
create or replace function public.vitaflow_access_status()
returns jsonb language plpgsql security definer set search_path = '' as $$
declare u auth.users%rowtype; a vitaflow_private.access%rowtype;
begin
  select * into u from auth.users where id=auth.uid();
  if not found or u.raw_app_meta_data->>'provider' is distinct from 'google' or u.email_confirmed_at is null or u.email is null then
    raise exception 'Google account required' using errcode='42501';
  end if;
  insert into vitaflow_private.access(user_id,email) values(u.id,u.email)
    on conflict(user_id) do update set email=excluded.email;
  select * into a from vitaflow_private.access where user_id=u.id;
  return jsonb_build_object('user_id',a.user_id,'email',a.email,'status',a.status,'is_admin',a.is_admin and a.status='approved');
end $$;
create or replace function public.vitaflow_admin_list()
returns jsonb language plpgsql security definer set search_path = '' as $$
begin
  if not exists(select 1 from vitaflow_private.access a join auth.users u on u.id=a.user_id where a.user_id=auth.uid() and a.status='approved' and a.is_admin and u.raw_app_meta_data->>'provider'='google' and u.email_confirmed_at is not null) then
    raise exception 'Administrator required' using errcode='42501';
  end if;
  return coalesce((select jsonb_agg(jsonb_build_object('user_id',a.user_id,'email',a.email,'status',a.status,'is_admin',a.is_admin,'requested_at',a.requested_at) order by a.requested_at desc) from vitaflow_private.access a),'[]'::jsonb);
end $$;
create or replace function public.vitaflow_admin_set(target_id uuid, new_status text)
returns jsonb language plpgsql security definer set search_path = '' as $$
begin
  if not exists(select 1 from vitaflow_private.access a join auth.users u on u.id=a.user_id where a.user_id=auth.uid() and a.status='approved' and a.is_admin and u.raw_app_meta_data->>'provider'='google' and u.email_confirmed_at is not null) then
    raise exception 'Administrator required' using errcode='42501';
  end if;
  if new_status is null or new_status not in ('approved','revoked','pending') then raise exception 'Invalid status'; end if;
  update vitaflow_private.access set status=new_status,changed_at=now(),changed_by=auth.uid() where user_id=target_id and not is_admin;
  if not found then raise exception 'Unknown or protected account'; end if;
  return jsonb_build_object('ok',true);
end $$;
revoke all on function public.vitaflow_access_status() from public, anon, authenticated;
revoke all on function public.vitaflow_admin_list() from public, anon, authenticated;
revoke all on function public.vitaflow_admin_set(uuid,text) from public, anon, authenticated;
grant execute on function public.vitaflow_access_status() to authenticated;
grant execute on function public.vitaflow_admin_list() to authenticated;
grant execute on function public.vitaflow_admin_set(uuid,text) to authenticated;
commit;
