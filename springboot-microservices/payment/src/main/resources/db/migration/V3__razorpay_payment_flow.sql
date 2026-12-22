-- Additive, non-destructive V3 migration for Razorpay Test Mode order, payment, signature & webhook idempotency

alter table public.payment drop constraint if exists payment_payment_method_check;
alter table public.payment
    add constraint payment_payment_method_check
        check (payment_method in ('PAYPAL', 'CREDIT_CARD', 'VISA', 'MASTER_CARD', 'BITCOIN', 'RAZORPAY'));

alter table public.payment add column if not exists currency varchar(16) not null default 'INR';
alter table public.payment add column if not exists razorpay_order_id varchar(128);
alter table public.payment add column if not exists razorpay_payment_id varchar(128);
alter table public.payment add column if not exists razorpay_signature varchar(256);

do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'uq_payment_razorpay_order_id'
    ) then
        alter table public.payment
            add constraint uq_payment_razorpay_order_id unique (razorpay_order_id);
    end if;
    if not exists (
        select 1 from pg_constraint where conname = 'uq_payment_razorpay_payment_id'
    ) then
        alter table public.payment
            add constraint uq_payment_razorpay_payment_id unique (razorpay_payment_id);
    end if;
end $$;

create table if not exists public.razorpay_webhook_event (
    event_key           varchar(128) not null primary key,
    event_type          varchar(64)  not null,
    razorpay_order_id   varchar(128),
    razorpay_payment_id varchar(128),
    processed_at        timestamp(6) not null
);

create index if not exists idx_webhook_rzp_order on public.razorpay_webhook_event (razorpay_order_id);
