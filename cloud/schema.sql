-- PostgreSQL 18. Run again at every start; it changes nothing that is there.
create table if not exists list(
  month text primary key, sha256 text not null unique, sig text not null, rows int not null, added timestamptz not null default now());
create table if not exists alert(                      -- one failed batch, as the government named it
  id text primary key, batch text not null, fold text not null, product text not null, brand text not null, maker text not null,
  exp text not null, reason text not null, months text[] not null, state text not null);
create table if not exists org(                        -- someone with a key; only a fingerprint of the key is kept
  id int generated always as identity primary key, name text not null, place text not null default '',
  role text not null check (role in ('shop', 'supplier', 'inspector', 'lists')),
  key_hash text not null unique, made_up bool not null default false, active bool not null default true);
create unique index if not exists org_name on org(role, lower(name));
create table if not exists stock(                      -- only lines that touch a listed batch; the rest of a file is never saved
  id int generated always as identity primary key, shop int not null references org, supplier int references org, supplier_name text not null,
  name text not null, batch text not null, exp text not null, maker text not null, held int not null check (held >= 0), seen timestamptz not null default now(),
  unique nulls not distinct (shop, batch, exp, name, supplier_name));
create index if not exists stock_supplier on stock(supplier);
create table if not exists match(
  alert text not null references alert, stock int not null references stock, answer text not null check (answer in ('MATCH', 'NEAR')),
  evidence jsonb not null, state text not null check (state in ('review', 'confirmed', 'rejected')), found timestamptz not null default now(), primary key (alert, stock));
create index if not exists match_state on match(state, stock);
create table if not exists decision(                   -- who said that a doubtful line is the listed batch, or not
  alert text not null, stock int not null, who int not null references org, decision text not null check (decision in ('confirmed', 'rejected')), at timestamptz not null default now(),
  primary key (alert, stock), foreign key (alert, stock) references match);
create table if not exists finding(                    -- how far the recall of a confirmed line is
  alert text not null, stock int not null, step text not null check (step in ('aside', 'returned', 'destroyed')), quantity int not null check (quantity > 0),
  who int not null references org, at timestamptz not null default now(), primary key (alert, stock, step), foreign key (alert, stock) references match);
create table if not exists log_new(                    -- saved together with the work itself, and moved into the chain a moment later
  id bigint generated always as identity primary key, at text not null, who text not null, what text not null, body jsonb not null, shop int, supplier int);
create table if not exists log(                        -- each line carries the fingerprint of the one before
  id bigint primary key, at text not null, who text not null, what text not null, body jsonb not null, prev text not null, hash text not null);
create or replace function keep_log() returns trigger language plpgsql as $$ begin raise exception 'the log can only grow'; end $$;
create or replace trigger log_only_grows before update or delete on log for each row execute function keep_log();
create or replace trigger log_not_emptied before truncate on log for each statement execute function keep_log();
