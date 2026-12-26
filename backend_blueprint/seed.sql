-- =====================================================================
-- Souqi Fi Jeebi (سوقي في جيبي | سوقي) — Initial PostgreSQL Seed Data
-- =====================================================================

INSERT INTO locations (state_ar, city_ar, neighborhood_ar) VALUES
  ('الخرطوم', 'الخرطوم', 'الرياض'),
  ('الخرطوم', 'الخرطوم', 'المنشية'),
  ('الخرطوم', 'أم درمان', 'المهندسين'),
  ('الخرطوم', 'بحري', 'كافوري'),
  ('البحر الأحمر', 'بورتسودان', 'حي المطار'),
  ('الجزيرة', 'ود مدني', 'الدرجة'),
  ('نهر النيل', 'عطبرة', 'المطار'),
  ('كسلا', 'كسلا', 'الختمية'),
  ('شمال كردفان', 'الأبيض', 'حي البترول'),
  ('الشمالية', 'دنقلا', 'حي الجمهورية')
ON CONFLICT DO NOTHING;

INSERT INTO categories (slug, name_ar, sort_order) VALUES
  ('cars', 'السيارات والمركبات', 1),
  ('real-estate', 'العقارات', 2),
  ('solar', 'الطاقة الشمسية والكهرباء', 3),
  ('phones', 'الموبايلات والتابلت', 4),
  ('electronics', 'الأجهزة الإلكترونية', 5),
  ('home', 'أثاث وأجهزة منزلية', 6),
  ('business', 'معدات وتجارة ومزارع', 7),
  ('jobs', 'وظائف وخدمات', 8)
ON CONFLICT (slug) DO NOTHING;

INSERT INTO packages (code, type, name_ar, price_sdg, duration_days, max_active_listings, max_images_per_listing, auto_renew) VALUES
  ('bump_once', 'bump', 'رفع وتجديد إعلان (Bump)', 15000, 1, 0, 6, FALSE),
  ('featured_7d', 'featured', 'تمييز وتثبيت إعلان (7 أيام)', 45000, 7, 0, 10, FALSE),
  ('store_basic', 'store', 'باقة المتجر الأساسي (30 يوماً)', 180000, 30, 25, 15, TRUE),
  ('store_pro', 'store', 'باقة المتجر الكبير (30 يوماً)', 420000, 30, 120, 15, TRUE),
  ('banner_sponsor', 'banner', 'بنر رعاية الصفحة الرئيسية (14 يوماً)', 650000, 14, 0, 15, FALSE)
ON CONFLICT (code) DO NOTHING;
