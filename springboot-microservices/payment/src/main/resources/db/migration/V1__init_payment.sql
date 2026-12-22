-- Non-destructive baseline schema matching existing Hibernate-created payment table.
create table if not exists public.payment
(
    id                 integer      not null primary key,
    amount             numeric(38, 2),
    order_id           integer,
    created_date       timestamp(6) not null,
    last_modified_date timestamp(6),
    payment_method     varchar(255)
        constraint payment_payment_method_check
            check (payment_method in ('PAYPAL', 'CREDIT_CARD', 'VISA', 'MASTER_CARD', 'BITCOIN'))
);

create sequence if not exists public.payment_seq start with 1 increment by 50;
