-- Manual rollback reference for V7__phase_b_returns_and_cod.sql
drop table if exists public.return_status_history;
drop table if exists public.return_request;
drop index if exists idx_customer_order_cod_pending;
alter table public.customer_line drop column if exists applied_bulk_rule_name;
alter table public.customer_line drop column if exists bulk_discount_amount;
alter table public.customer_order drop column if exists cod_collected_by;
alter table public.customer_order drop column if exists cod_collected_at;
alter table public.customer_order drop column if exists cod_confirmed;
alter table public.customer_order drop column if exists bulk_discount_amount;
alter table public.customer_order drop column if exists shipping_landmark;
alter table public.customer_order drop column if exists shipping_country;
alter table public.customer_order drop column if exists shipping_state;
alter table public.customer_order drop column if exists shipping_city;
alter table public.customer_order drop column if exists shipping_phone;
alter table public.customer_order drop column if exists shipping_full_name;
alter table public.customer_order drop constraint if exists customer_order_payment_method_check;
alter table public.customer_order
    add constraint customer_order_payment_method_check
        check (payment_method in ('PAYPAL', 'CREDIT_CARD', 'VISA', 'MASTER_CARD', 'BITCOIN', 'RAZORPAY'));
