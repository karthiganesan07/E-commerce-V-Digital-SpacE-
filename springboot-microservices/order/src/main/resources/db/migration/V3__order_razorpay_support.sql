-- Additive V3 migration allowing RAZORPAY payment method on customer_order

alter table public.customer_order drop constraint if exists customer_order_payment_method_check;
alter table public.customer_order
    add constraint customer_order_payment_method_check
        check (payment_method in ('PAYPAL', 'CREDIT_CARD', 'VISA', 'MASTER_CARD', 'BITCOIN', 'RAZORPAY'));
