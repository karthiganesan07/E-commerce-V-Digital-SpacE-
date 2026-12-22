-- Additive, non-destructive V4 migration for Order refund state tracking

alter table public.customer_order add column if not exists refund_id varchar(128);
alter table public.customer_order add column if not exists refund_amount numeric(38, 2);
alter table public.customer_order add column if not exists refund_status varchar(32) default 'NONE';
alter table public.customer_order add column if not exists refund_error varchar(500);
alter table public.customer_order add column if not exists refund_initiated_at timestamp(6);
alter table public.customer_order add column if not exists refunded_at timestamp(6);

do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'customer_order_refund_status_check'
    ) then
        alter table public.customer_order
            add constraint customer_order_refund_status_check
                check (refund_status is null or refund_status in ('NONE', 'REFUND_PENDING', 'REFUND_PROCESSING', 'REFUNDED', 'REFUND_FAILED'));
    end if;
end $$;
