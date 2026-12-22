-- Additive, non-destructive M4 migration for DeskForge PaymentProvider & Refunds

alter table public.payment add column if not exists transaction_id varchar(128);
alter table public.payment add column if not exists idempotency_key varchar(255);
alter table public.payment add column if not exists order_reference varchar(255);
alter table public.payment add column if not exists customer_id varchar(255);
alter table public.payment add column if not exists status varchar(32) not null default 'SUCCEEDED';
alter table public.payment add column if not exists failure_reason varchar(500);
alter table public.payment add column if not exists provider_name varchar(64) not null default 'SIMULATED';
alter table public.payment add column if not exists refunded_at timestamp(6);

update public.payment
set transaction_id = 'TX-LEGACY-' || id
where transaction_id is null;

alter table public.payment alter column transaction_id set not null;

do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'uq_payment_transaction_id'
    ) then
        alter table public.payment
            add constraint uq_payment_transaction_id unique (transaction_id);
    end if;
    if not exists (
        select 1 from pg_constraint where conname = 'uq_payment_idempotency_key'
    ) then
        alter table public.payment
            add constraint uq_payment_idempotency_key unique (idempotency_key);
    end if;
    if not exists (
        select 1 from pg_constraint where conname = 'payment_status_check'
    ) then
        alter table public.payment
            add constraint payment_status_check
                check (status in ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED'));
    end if;
end $$;

create index if not exists idx_payment_order_id on public.payment (order_id);
create index if not exists idx_payment_customer_id on public.payment (customer_id);
