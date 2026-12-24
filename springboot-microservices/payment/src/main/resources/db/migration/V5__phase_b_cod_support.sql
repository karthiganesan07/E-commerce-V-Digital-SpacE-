-- Additive, non-destructive V5 migration for Cash on Delivery (COD) support (EXT-21)
-- Preserves all 54+ existing payment records untouched.

alter table public.payment drop constraint if exists payment_payment_method_check;
alter table public.payment
    add constraint payment_payment_method_check
        check (payment_method in ('PAYPAL', 'CREDIT_CARD', 'VISA', 'MASTER_CARD', 'BITCOIN', 'RAZORPAY', 'COD'));

alter table public.payment drop constraint if exists payment_status_check;
alter table public.payment
    add constraint payment_status_check
        check (status in ('PENDING', 'PAYMENT_DUE_ON_DELIVERY', 'SUCCEEDED', 'FAILED', 'REFUND_PENDING', 'REFUND_PROCESSING', 'REFUNDED', 'REFUND_FAILED'));

alter table public.payment add column if not exists collected_at timestamp(6);
alter table public.payment add column if not exists collected_by varchar(128);
alter table public.payment add column if not exists collection_reference varchar(128);

create index if not exists idx_payment_method_status on public.payment (payment_method, status);
