-- Non-destructive baseline schema matching existing Hibernate-created order tables.
create table if not exists public.customer_order
(
    id                 integer          not null primary key,
    total_amount       numeric(38, 2),
    created_date       timestamp(6)     not null,
    last_modified_date timestamp(6),
    customer_id        varchar(255),
    payment_method     varchar(255)
        constraint customer_order_payment_method_check
            check (payment_method in ('PAYPAL', 'CREDIT_CARD', 'VISA', 'MASTER_CARD', 'BITCOIN')),
    reference          varchar(255)     not null
        constraint customer_order_reference_key unique
);

create table if not exists public.customer_line
(
    id         integer          not null primary key,
    order_id   integer
        constraint fkto9ekphtnx0yih4dgg4qjkvtc
            references public.customer_order (id),
    product_id integer,
    quantity   double precision not null
);

create sequence if not exists public.customer_order_seq start with 1 increment by 50;
create sequence if not exists public.customer_line_seq start with 1 increment by 50;
