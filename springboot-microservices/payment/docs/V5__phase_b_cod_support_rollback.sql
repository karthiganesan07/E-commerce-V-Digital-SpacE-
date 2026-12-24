-- Manual rollback reference for V5__phase_b_cod_support.sql (only run if no COD rows remain)
drop index if exists idx_payment_method_status;
alter table public.payment drop column if exists collection_reference;
alter table public.payment drop column if exists collected_by;
alter table public.payment drop column if exists collected_at;
alter table public.payment drop constraint if exists payment_status_check;
alter table public.payment
    add constraint payment_status_check
        check (status in ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUND_PENDING', 'REFUND_PROCESSING', 'REFUNDED', 'REFUND_FAILED'));
alter table public.payment drop constraint if exists payment_payment_method_check;
alter table public.payment
    add constraint payment_payment_method_check
        check (payment_method in ('PAYPAL', 'CREDIT_CARD', 'VISA', 'MASTER_CARD', 'BITCOIN', 'RAZORPAY'));
