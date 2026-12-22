-- Additive, non-destructive M4 migration for DeskForge Order lifecycle & Saga compensation

alter table public.customer_order add column if not exists idempotency_key varchar(255);
alter table public.customer_order add column if not exists subtotal_amount numeric(38, 2);
alter table public.customer_order add column if not exists discount_amount numeric(38, 2) not null default 0.00;
alter table public.customer_order add column if not exists coupon_code varchar(64);
alter table public.customer_order add column if not exists status varchar(32) not null default 'CONFIRMED';
alter table public.customer_order add column if not exists failure_reason varchar(500);
alter table public.customer_order add column if not exists shipping_street varchar(255);
alter table public.customer_order add column if not exists shipping_house_number varchar(64);
alter table public.customer_order add column if not exists shipping_zip_code varchar(32);
alter table public.customer_order add column if not exists payment_id integer;

do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'uq_customer_order_idempotency_key'
    ) then
        alter table public.customer_order
            add constraint uq_customer_order_idempotency_key unique (idempotency_key);
    end if;
    if not exists (
        select 1 from pg_constraint where conname = 'customer_order_status_check'
    ) then
        alter table public.customer_order
            add constraint customer_order_status_check
                check (status in ('PENDING', 'CONFIRMED', 'PAYMENT_FAILED', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED'));
    end if;
end $$;

create index if not exists idx_customer_order_customer_created
    on public.customer_order (customer_id, created_date desc);

alter table public.customer_line add column if not exists product_name varchar(255);
alter table public.customer_line add column if not exists unit_price numeric(38, 2);
alter table public.customer_line add column if not exists line_total numeric(38, 2);
