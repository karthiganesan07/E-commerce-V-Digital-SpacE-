-- Additive, idempotent, reversible V8 migration for 16 verified CC/PD Networking product images.
-- Prepared in Phase A (EXT-06). DO NOT APPLY to live PostgreSQL without explicit user approval.
-- Remaining 12 Networking SKUs remain on existing .svg placeholders pending authentic brand/model photography.
-- Attribution & license log: springboot-microservices/product/docs/V8__networking_images_attribution.json
-- Rollback script: springboot-microservices/product/docs/V8__networking_verified_images_rollback.sql

update public.product set image_url = '/images/products/df-net-701.jpg', updated_at = now() where upper(sku) = 'DF-NET-701';
update public.product set image_url = '/images/products/df-rtr-01.jpg', updated_at = now() where upper(sku) = 'DF-RTR-01';
update public.product set image_url = '/images/products/df-rtr-02.jpg', updated_at = now() where upper(sku) = 'DF-RTR-02';
update public.product set image_url = '/images/products/df-rtr-03.jpg', updated_at = now() where upper(sku) = 'DF-RTR-03';
update public.product set image_url = '/images/products/df-msh-01.jpg', updated_at = now() where upper(sku) = 'DF-MSH-01';
update public.product set image_url = '/images/products/df-msh-02.jpg', updated_at = now() where upper(sku) = 'DF-MSH-02';
update public.product set image_url = '/images/products/df-net-702.jpg', updated_at = now() where upper(sku) = 'DF-NET-702';
update public.product set image_url = '/images/products/df-swt-01.jpg', updated_at = now() where upper(sku) = 'DF-SWT-01';
update public.product set image_url = '/images/products/df-swt-02.jpg', updated_at = now() where upper(sku) = 'DF-SWT-02';
update public.product set image_url = '/images/products/df-swt-04.jpg', updated_at = now() where upper(sku) = 'DF-SWT-04';
update public.product set image_url = '/images/products/df-nad-01.jpg', updated_at = now() where upper(sku) = 'DF-NAD-01';
update public.product set image_url = '/images/products/df-nad-03.jpg', updated_at = now() where upper(sku) = 'DF-NAD-03';
update public.product set image_url = '/images/products/df-nad-05.jpg', updated_at = now() where upper(sku) = 'DF-NAD-05';
update public.product set image_url = '/images/products/df-lan-02.jpg', updated_at = now() where upper(sku) = 'DF-LAN-02';
update public.product set image_url = '/images/products/df-lan-04.jpg', updated_at = now() where upper(sku) = 'DF-LAN-04';
update public.product set image_url = '/images/products/df-lan-05.jpg', updated_at = now() where upper(sku) = 'DF-LAN-05';
