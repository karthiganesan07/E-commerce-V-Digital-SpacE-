-- Rollback script for product V9__phase_b_fts_restock_bulk_pricing.sql (stored outside db/migration).
drop table if exists public.bulk_pricing_rule;
drop table if exists public.restock_subscription;
drop trigger if exists trg_category_refresh_product_search on public.category;
drop trigger if exists trg_product_search_vector on public.product;
drop function if exists public.trg_category_search_vector_fn();
drop function if exists public.trg_product_search_vector_fn();
drop function if exists public.compute_product_search_vector(varchar, varchar, varchar, varchar, text, integer, integer);
drop index if exists public.idx_product_search_vector;
drop index if exists public.idx_product_sku_lower;
alter table public.product drop column if exists search_vector;
