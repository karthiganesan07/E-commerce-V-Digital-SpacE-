-- Additive, non-destructive V4 migration for Razorpay refund tracking & idempotent states

alter table public.payment drop constraint if exists payment_status_check;
alter table public.payment
    add constraint payment_status_check
        check (status in ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUND_PENDING', 'REFUND_PROCESSING', 'REFUNDED', 'REFUND_FAILED'));

alter table public.payment add column if not exists refund_id varchar(128);
alter table public.payment add column if not exists refund_amount numeric(38, 2);
alter table public.payment add column if not exists refund_status varchar(32);
alter table public.payment add column if not exists refund_error varchar(500);
alter table public.payment add column if not exists refund_initiated_at timestamp(6);

do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'uq_payment_refund_id'
    ) then
        alter table public.payment
            add constraint uq_payment_refund_id unique (refund_id);
    end if;
end $$;
