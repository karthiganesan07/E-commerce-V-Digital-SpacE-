-- Safe, additive, idempotent V4 catalog expansion for DeskForge IT & Electronics (INR pricing)

alter table public.product add column if not exists brand varchar(120);

update public.product
set brand = 'DeskForge Studio'
where brand is null;

-- Add the 14 expanded IT & Electronics categories without duplicating existing names
insert into public.category (id, name, description)
select nextval('category_seq'), v.name, v.description
from (
    values
        ('Laptops', 'Ultrabooks, business workstations, and high-refresh gaming laptops'),
        ('Desktops & Gaming PCs', 'Pre-built tower workstations, creator rigs, and RGB gaming desktops'),
        ('Monitors & Displays', '4K creator panels, high-Hz gaming monitors, and dual-screen displays'),
        ('PC Components', 'CPUs, GPUs, motherboards, DDR5 RAM, NVMe SSDs, PSUs, cabinets, and coolers'),
        ('Keyboards & Mice', 'Mechanical keyboards, low-DPI esports mice, and wireless desk combos'),
        ('Computer Accessories', 'Webcams, studio headphones, speakers, mousepads, USB-C hubs, stands, and cooling pads'),
        ('Networking', 'Wi-Fi 6/6E routers, managed Gigabit switches, USB adapters, and Cat6 LAN cables'),
        ('Printers & Scanners', 'Wireless ink-tank printers, duplex laser printers, and flatbed scanners'),
        ('Smartphones & Tablets', '5G productivity smartphones, styluses, and high-resolution creator tablets'),
        ('Storage Devices', 'Portable external HDDs, USB-C SSDs, high-speed pen drives, and microSDXC cards'),
        ('Power & Backup', 'Pure sine-wave UPS backups, PD fast-charge power banks, and surge protectors'),
        ('Gaming Accessories', 'Wireless hall-effect controllers, capture cards, RGB desk mats, and racing gear'),
        ('Projectors', 'Full HD home cinema projectors and bright portable business projectors'),
        ('Cables & Adapters', 'Braided HDMI 2.1, DisplayPort 1.4, Thunderbolt 4, and USB-C PD adapters')
) as v(name, description)
where not exists (
    select 1 from public.category c where lower(c.name) = lower(v.name)
);

-- Seed 44 realistic IT & Electronics products in INR (non-duplicating by SKU or name)
insert into public.product (
    id, sku, name, brand, description, available_quantity, price,
    image_url, low_stock_threshold, active, created_at, updated_at, category_id
)
select
    nextval('product_seq'),
    v.sku,
    v.name,
    v.brand,
    v.description,
    v.qty,
    v.price,
    v.image_url,
    v.threshold,
    true,
    now(),
    now(),
    (select c.id from public.category c where lower(c.name) = lower(v.cat_name) limit 1)
from (
    values
        -- Laptops
        ('DF-LAP-101', 'ThinkPad E14 Gen 5 Business Laptop', 'Lenovo', '14-inch FHD+ IPS, Ryzen 5 7530U, 16GB DDR4, 512GB NVMe SSD, aluminum chassis.', 14, 58990.00, '/images/laptops.svg', 5, 'Laptops'),
        ('DF-LAP-102', 'ROG Strix G16 Gaming Laptop', 'ASUS', '16-inch 165Hz FHD+, Core i7-13650HX, RTX 4060 8GB, 16GB DDR5, 1TB Gen4 SSD.', 8, 129990.00, '/images/laptops.svg', 4, 'Laptops'),
        ('DF-LAP-103', 'MacBook Air 13 M3 Ultrabook', 'Apple', '13.6-inch Liquid Retina, Apple M3 8-core chip, 16GB unified RAM, 512GB SSD.', 11, 114900.00, '/images/laptops.svg', 4, 'Laptops'),

        -- Desktops & Gaming PCs
        ('DF-DSK-201', 'ProStation RTX 4070 Super Gaming PC', 'DeskForge Builds', 'Ryzen 7 7700X, RTX 4070 Super 12GB, 32GB DDR5, 1TB NVMe, 750W Gold PSU.', 5, 148990.00, '/images/desktops-gaming-pcs.svg', 3, 'Desktops & Gaming PCs'),
        ('DF-DSK-202', 'OptiPlex 7010 SFF Office Desktop', 'Dell', 'Intel Core i5-13500, 16GB RAM, 512GB SSD, Wi-Fi 6, compact commercial tower.', 16, 54990.00, '/images/desktops-gaming-pcs.svg', 5, 'Desktops & Gaming PCs'),
        ('DF-DSK-203', 'Aegis Creator Ryzen 9 Workstation', 'MSI', 'Ryzen 9 7900, 64GB DDR5, 2TB NVMe Gen4, liquid cooled studio desktop tower.', 4, 179990.00, '/images/desktops-gaming-pcs.svg', 4, 'Desktops & Gaming PCs'),

        -- Monitors & Displays
        ('DF-MON-301', 'UltraSharp U2723QE 27-inch 4K IPS Black Monitor', 'Dell', '27-inch 4K UHD IPS Black panel, 98% DCI-P3, USB-C 90W PD hub, ergonomic stand.', 12, 46990.00, '/images/monitors-displays.svg', 5, 'Monitors & Displays'),
        ('DF-MON-302', 'Odyssey G5 32-inch QHD 165Hz Curved Monitor', 'Samsung', '32-inch 1000R curved VA panel, 2560x1440 QHD, 165Hz, 1ms MPRT, FreeSync.', 9, 24999.00, '/images/monitors-displays.svg', 4, 'Monitors & Displays'),
        ('DF-MON-303', 'Nitro VG240Y 24-inch 180Hz IPS Gaming Display', 'Acer', '23.8-inch Full HD IPS, 180Hz refresh, 0.5ms VRB, HDR10, HDMI 2.0 & DP.', 24, 11499.00, '/images/monitors-displays.svg', 6, 'Monitors & Displays'),

        -- PC Components (CPU, GPU, Motherboard, RAM, SSD, PSU, Cabinet, Cooling)
        ('DF-CMP-401', 'Ryzen 7 7800X3D AM5 Desktop Processor', 'AMD', '8-Core 16-Thread CPU with 3D V-Cache 96MB L3, boost up to 5.0GHz, AM5 socket.', 15, 38990.00, '/images/pc-components.svg', 5, 'PC Components'),
        ('DF-CMP-402', 'GeForce RTX 4060 Ti WINDFORCE OC 8GB GPU', 'GIGABYTE', '8GB GDDR6 graphics card, dual WINDFORCE fans, DLSS 3 Frame Generation.', 10, 39990.00, '/images/pc-components.svg', 4, 'PC Components'),
        ('DF-CMP-403', 'MAG B650 TOMAHAWK WIFI AM5 Motherboard', 'MSI', 'ATX DDR5 motherboard, 14+2+1 power phases, triple M.2 slots, 2.5G LAN, Wi-Fi 6E.', 11, 21499.00, '/images/pc-components.svg', 4, 'PC Components'),
        ('DF-CMP-404', 'Vengeance 32GB (2x16GB) DDR5 6000MHz CL30 RAM', 'Corsair', 'High-speed DDR5 desktop memory kit with aluminum heatspreader, EXPO & XMP 3.0.', 28, 10999.00, '/images/pc-components.svg', 6, 'PC Components'),
        ('DF-CMP-405', '990 PRO 1TB PCIe 4.0 NVMe M.2 SSD', 'Samsung', 'Seq read 7450 MB/s, write 6900 MB/s internal M.2 2280 solid state drive.', 30, 9999.00, '/images/pc-components.svg', 8, 'PC Components'),
        ('DF-CMP-406', 'RM750e 750W 80+ Gold Fully Modular PSU', 'Corsair', 'ATX 3.0 PCIe 5.0 ready modular power supply with low-noise 120mm rifle fan.', 18, 9499.00, '/images/pc-components.svg', 5, 'PC Components'),
        ('DF-CMP-407', 'H5 Flow RGB Compact Mid-Tower Cabinet', 'NZXT', 'Perforated front airflow PC case, tempered glass side panel, dual 140mm RGB fans.', 12, 8999.00, '/images/pc-components.svg', 4, 'PC Components'),
        ('DF-CMP-408', 'AK620 Dual-Tower CPU Air Cooler', 'DeepCool', 'Dual 120mm FDB fans, 6 copper heat pipes, zero RAM interference tower cooler.', 19, 5499.00, '/images/pc-components.svg', 5, 'PC Components'),

        -- Keyboards & Mice
        ('DF-KBM-501', 'K2 Pro QMK/VIA Wireless Mechanical Keyboard', 'Keychron', '75% compact hot-swappable tactile switch keyboard, PBT keycaps, Mac/Windows.', 22, 9499.00, '/images/keyboards-mice.svg', 6, 'Keyboards & Mice'),
        ('DF-KBM-502', 'MX Master 3S Wireless Performance Mouse', 'Logitech', '8000 DPI MagSpeed scroll wheel, quiet clicks, multi-device Flow USB-C mouse.', 17, 8995.00, '/images/keyboards-mice.svg', 5, 'Keyboards & Mice'),
        ('DF-KBM-503', 'G304 LIGHTSPEED Wireless Gaming Mouse', 'Logitech', 'HERO 12K sensor, 250h battery life on single AA, 99g ultra-light chassis.', 35, 2995.00, '/images/keyboards-mice.svg', 8, 'Keyboards & Mice'),

        -- Computer Accessories
        ('DF-ACC-601', 'C920 Pro HD 1080p Streaming Webcam', 'Logitech', 'Full HD 1080p glass lens webcam, dual stereo mics, automatic low-light fix.', 25, 6495.00, '/images/computer-accessories.svg', 6, 'Computer Accessories'),
        ('DF-ACC-602', 'Cloud III Wired DTS Headphone with Mic', 'HyperX', '53mm angled drivers, memory foam ear cushions, detachable noise-cancelling mic.', 20, 7990.00, '/images/computer-accessories.svg', 5, 'Computer Accessories'),
        ('DF-ACC-603', '8-in-1 Aluminum USB-C Hub & Stand Combo', 'Anker', 'Dual 4K HDMI 60Hz, 100W PD pass-through, Gigabit Ethernet hub with alloy stand.', 30, 3499.00, '/images/computer-accessories.svg', 8, 'Computer Accessories'),
        ('DF-ACC-604', 'Dual-Fan 5-Level Laptop Cooling Pad + Desk Mat', 'Cooler Master', 'Quiet 160mm cooling pad with height adjustment bundled with XL stitched mousepad.', 27, 2299.00, '/images/computer-accessories.svg', 6, 'Computer Accessories'),
        ('DF-ACC-605', 'Pebble V3 USB-C Desktop Speakers (16W Peak)', 'Creative', 'Minimalist 2.0 desktop speakers with Bluetooth 5.0 and USB-C audio/power.', 18, 3299.00, '/images/computer-accessories.svg', 5, 'Computer Accessories'),

        -- Networking
        ('DF-NET-701', 'Archer AX73 AX5400 Dual-Band Wi-Fi 6 Router', 'TP-Link', '5400 Mbps 6-stream Gigabit router, 6 high-gain antennas, OneMesh support.', 19, 8999.00, '/images/networking.svg', 5, 'Networking'),
        ('DF-NET-702', 'GS308E 8-Port Gigabit Smart Managed Switch', 'Netgear', '8-port 10/100/1000 Mbps fanless metal switch with VLAN & QoS web management.', 14, 3499.00, '/images/networking.svg', 4, 'Networking'),
        ('DF-NET-703', 'Archer TX20U Plus AX1800 Wi-Fi 6 USB Adapter & Cat6 Pack', 'TP-Link', 'High-gain USB 3.0 Wi-Fi 6 receiver bundled with 10m shielded Cat6 Gigabit cable.', 26, 2499.00, '/images/networking.svg', 6, 'Networking'),

        -- Printers & Scanners
        ('DF-PRT-801', 'EcoTank L3250 Wi-Fi All-in-One Ink Tank Printer', 'Epson', 'Print, scan & copy wirelessly with spill-free refillable high-yield ink bottles.', 9, 13499.00, '/images/printers-scanners.svg', 4, 'Printers & Scanners'),
        ('DF-PRT-802', 'HL-L2321D Auto Duplex Monochrome Laser Printer', 'Brother', '30 ppm crisp laser printing with automatic two-sided duplex and 250-sheet tray.', 7, 11999.00, '/images/printers-scanners.svg', 5, 'Printers & Scanners'),
        ('DF-PRT-803', 'CanoScan LiDE 300 Flatbed Document Scanner', 'Canon', '2400x2400 dpi compact USB-powered document & photo scanner with EZ buttons.', 12, 5499.00, '/images/printers-scanners.svg', 4, 'Printers & Scanners'),

        -- Smartphones & Tablets
        ('DF-MOB-901', 'Galaxy Tab S9 FE 10.9-inch Wi-Fi Tablet (S Pen Included)', 'Samsung', '90Hz 2K display, Exynos 1380, IP68 S Pen in box, 128GB expandable storage.', 11, 34999.00, '/images/smartphones-tablets.svg', 4, 'Smartphones & Tablets'),
        ('DF-MOB-902', 'OnePlus 12R 5G Smartphone (16GB / 256GB)', 'OnePlus', 'Snapdragon 8 Gen 2, 120Hz ProXDR AMOLED, 5500mAh battery, 100W SUPERVOOC.', 13, 42999.00, '/images/smartphones-tablets.svg', 4, 'Smartphones & Tablets'),
        ('DF-MOB-903', 'iPad 10th Gen 10.9-inch Wi-Fi 64GB', 'Apple', 'Liquid Retina display, A14 Bionic, landscape 12MP Ultra Wide camera, USB-C.', 16, 33900.00, '/images/smartphones-tablets.svg', 5, 'Smartphones & Tablets'),

        -- Storage Devices
        ('DF-STR-1001', 'My Passport 2TB USB 3.2 Portable External HDD', 'WD', 'Hardware AES-256 encryption, backup software, slim 2TB USB-A/C external drive.', 32, 6299.00, '/images/storage-devices.svg', 8, 'Storage Devices'),
        ('DF-STR-1002', 'T7 Shield 1TB Rugged USB 3.2 Gen 2 External SSD', 'Samsung', '1050 MB/s read/write IP65 water & drop-resistant USB-C portable SSD.', 21, 9499.00, '/images/storage-devices.svg', 6, 'Storage Devices'),
        ('DF-STR-1003', 'Ultra Dual Drive Go 128GB USB-C + SanDisk Extreme 128GB microSDXC', 'SanDisk', 'Dual USB-C/Type-A 150 MB/s pen drive paired with A2 U3 V30 4K memory card.', 45, 1999.00, '/images/storage-devices.svg', 10, 'Storage Devices'),

        -- Power & Backup
        ('DF-PWR-1101', 'Back-UPS BX1100C-IN 1100VA / 660W Desktop UPS', 'APC', 'Automatic Voltage Regulation, 4 Indian 3-pin battery backup outlets for PC/router.', 14, 6799.00, '/images/power-backup.svg', 5, 'Power & Backup'),
        ('DF-PWR-1102', 'Prime 20000mAh 100W Laptop Fast-Charge Power Bank', 'Anker', 'Dual USB-C 100W PD + USB-A airline-safe power bank for MacBooks and phones.', 18, 6999.00, '/images/power-backup.svg', 5, 'Power & Backup'),
        ('DF-PWR-1103', '6-Socket 2000J Heavy-Duty Surge Protector Strip (2m)', 'Belkin', '6 universal sockets, child safety shutters, 2000-joule spike & lightning shield.', 40, 1499.00, '/images/power-backup.svg', 10, 'Power & Backup'),

        -- Gaming Accessories
        ('DF-GAM-1201', 'ROG Raikiri Wireless Hall-Effect Gaming Controller', 'ASUS', 'Tri-mode 2.4GHz/Bluetooth/USB-C pro gamepad, rear paddles, adjustable triggers.', 15, 7999.00, '/images/gaming-accessories.svg', 5, 'Gaming Accessories'),
        ('DF-GAM-1202', 'HD60 X 4K60 HDR10 External Capture Card', 'Elgato', 'Zero-lag 4K60 passthrough & 1080p60/1440p60 streaming capture over USB 3.0.', 8, 16990.00, '/images/gaming-accessories.svg', 4, 'Gaming Accessories'),
        ('DF-GAM-1203', 'Gigantus V2 XXL Micro-Weave Gaming Mousepad + Wrist Rest', 'Razer', '940x410mm textured low-friction desk mat with non-slip rubber base.', 34, 2499.00, '/images/gaming-accessories.svg', 8, 'Gaming Accessories'),

        -- Projectors
        ('DF-PRJ-1301', 'TH575 Full HD 3800-Lumen Low-Lag Home Projector', 'BenQ', 'Native 1080p DLP projector, 16.7ms game mode input lag, 10W speaker, dual HDMI.', 6, 62990.00, '/images/projectors.svg', 3, 'Projectors'),
        ('DF-PRJ-1302', 'CO-FH02 Full HD 3000-Lumen 3LCD Smart Projector', 'Epson', '3000 lumens color/white brightness, Android TV dongle included, up to 391" image.', 7, 51990.00, '/images/projectors.svg', 3, 'Projectors'),
        ('DF-PRJ-1303', 'Wanbo Mozart 1 Pro Native 1080p Portable Projector', 'Wanbo', 'Auto-focus & keystone, 900 ANSI lumens, sealed optical engine, dual 8W speakers.', 10, 26990.00, '/images/projectors.svg', 4, 'Projectors'),

        -- Cables & Adapters
        ('DF-CBL-1401', '2m Certified Braided Ultra High-Speed HDMI 2.1 Cable (8K60/4K120)', 'UGREEN', '48Gbps bandwidth, eARC, VRR, nylon braided HDMI 2.1 cable for consoles & 4K monitors.', 60, 899.00, '/images/cables-adapters.svg', 15, 'Cables & Adapters'),
        ('DF-CBL-1402', '1.8m USB-C to DisplayPort 1.4 8K60Hz / 4K144Hz Adapter Cable', 'Cable Matters', 'Bi-directional plug-and-play Thunderbolt 4/USB-C to DisplayPort aluminum cable.', 38, 1399.00, '/images/cables-adapters.svg', 10, 'Cables & Adapters'),
        ('DF-CBL-1403', '65W GaN 3-Port USB-C Fast Wall Adapter + 100W Braided Cable', 'Anker', 'Compact GaN II 3-port charger with 2m 100W E-Marker braided USB-C to USB-C cable.', 42, 2799.00, '/images/cables-adapters.svg', 10, 'Cables & Adapters')
) as v(sku, name, brand, description, qty, price, image_url, threshold, cat_name)
where not exists (
    select 1 from public.product p
    where upper(p.sku) = upper(v.sku) or lower(p.name) = lower(v.name)
);
