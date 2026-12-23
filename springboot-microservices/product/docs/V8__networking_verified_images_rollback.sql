-- Rollback script for V8__networking_verified_images.sql (stored outside db/migration so Flyway ignores it).
-- Restores the exact original .svg placeholder URLs for all 16 updated Networking SKUs.

update public.product set image_url = '/images/networking.svg', updated_at = now() where upper(sku) = 'DF-NET-701';
update public.product set image_url = '/images/wifi-routers.svg', updated_at = now() where upper(sku) = 'DF-RTR-01';
update public.product set image_url = '/images/wifi-routers.svg', updated_at = now() where upper(sku) = 'DF-RTR-02';
update public.product set image_url = '/images/wifi-routers.svg', updated_at = now() where upper(sku) = 'DF-RTR-03';
update public.product set image_url = '/images/mesh-wifi.svg', updated_at = now() where upper(sku) = 'DF-MSH-01';
update public.product set image_url = '/images/mesh-wifi.svg', updated_at = now() where upper(sku) = 'DF-MSH-02';
update public.product set image_url = '/images/networking.svg', updated_at = now() where upper(sku) = 'DF-NET-702';
update public.product set image_url = '/images/switches.svg', updated_at = now() where upper(sku) = 'DF-SWT-01';
update public.product set image_url = '/images/switches.svg', updated_at = now() where upper(sku) = 'DF-SWT-02';
update public.product set image_url = '/images/switches.svg', updated_at = now() where upper(sku) = 'DF-SWT-04';
update public.product set image_url = '/images/network-adapters.svg', updated_at = now() where upper(sku) = 'DF-NAD-01';
update public.product set image_url = '/images/network-adapters.svg', updated_at = now() where upper(sku) = 'DF-NAD-03';
update public.product set image_url = '/images/network-adapters.svg', updated_at = now() where upper(sku) = 'DF-NAD-05';
update public.product set image_url = '/images/lan-cables.svg', updated_at = now() where upper(sku) = 'DF-LAN-02';
update public.product set image_url = '/images/lan-cables.svg', updated_at = now() where upper(sku) = 'DF-LAN-04';
update public.product set image_url = '/images/lan-cables.svg', updated_at = now() where upper(sku) = 'DF-LAN-05';
