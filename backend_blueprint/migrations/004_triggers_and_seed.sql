-- =====================================================================
-- Migration 004: Immutable Guards (trg_prevent_final_receipt_mutation)
-- + Append-Only Protection + Official 6 Pricing Plans Seed (SDG)
-- NO pre-added bank accounts, wallets, beneficiary names, or WhatsApp links.
-- =====================================================================

-- 1) Guard function preventing mutation or deletion of finalized payment requests
CREATE OR REPLACE FUNCTION prevent_final_receipt_mutation()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.status IN ('approved', 'rejected') THEN
            RAISE EXCEPTION 'FINAL_RECEIPT_IMMUTABLE: Cannot delete finalized payment_request % (status=%)',
                OLD.id, OLD.status
                USING ERRCODE = '55000';
        END IF;
        RETURN OLD;
    END IF;

    IF OLD.status IN ('approved', 'rejected') THEN
        RAISE EXCEPTION 'FINAL_RECEIPT_IMMUTABLE: Cannot mutate finalized payment_request % (status=%)',
            OLD.id, OLD.status
            USING ERRCODE = '55000';
    END IF;

    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_prevent_final_receipt_mutation ON payment_requests;
CREATE TRIGGER trg_prevent_final_receipt_mutation
    BEFORE UPDATE OR DELETE ON payment_requests
    FOR EACH ROW
    EXECUTE FUNCTION prevent_final_receipt_mutation();

-- 2) Append-only guards for audit_logs and notification_deliveries
CREATE OR REPLACE FUNCTION prevent_append_only_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'APPEND_ONLY_TABLE: % on % is strictly prohibited', TG_OP, TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_logs_append_only ON audit_logs;
CREATE TRIGGER trg_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW
    EXECUTE FUNCTION prevent_append_only_mutation();

DROP TRIGGER IF EXISTS trg_notification_deliveries_append_only ON notification_deliveries;
CREATE TRIGGER trg_notification_deliveries_append_only
    BEFORE UPDATE OR DELETE ON notification_deliveries
    FOR EACH ROW
    EXECUTE FUNCTION prevent_append_only_mutation();

-- 3) Official Approved Pricing Plans (editable from Admin Settings)
INSERT INTO subscription_plans (id, code, kind, name_ar, description_ar, price_sdg, duration_days, is_one_time, sort_order)
VALUES
    ('plan_weekly',       'WEEKLY_7D',      'subscription', 'اشتراك أسبوعي (7 أيام)',          'نشر وإدارة إعلاناتك مع أولوية الظهور لمدة 7 أيام.',         3500,   7, FALSE, 1),
    ('plan_monthly',      'MONTHLY_30D',    'subscription', 'اشتراك شهري (30 يوماً)',           'باقة شهرية متكاملة للبائعين والمتاجر النشطة لمدة 30 يوماً.', 10000,  30, FALSE, 2),
    ('plan_quarterly',    'QUARTERLY_90D',  'subscription', 'اشتراك 3 شهور (90 يوماً)',         'توفير أفضل للمتاجر المتنامية لمدة 3 أشهر متواصلة.',         25000,  90, FALSE, 3),
    ('plan_yearly',       'YEARLY_365D',    'subscription', 'اشتراك سنوي (365 يوماً)',          'أعلى قيمة طوال العام مع تغطية كاملة لمدة 365 يوماً.',       80000, 365, FALSE, 4),
    ('boost_featured_7d', 'FEATURED_7D',    'featured',     'تمييز منشور (Featured - 7 أيام)', 'إظهار إعلانك في أعلى النتائج مع شارة مميّز لمدة 7 أيام.',    1000,   7, FALSE, 5),
    ('boost_bump_once',   'BUMP_ONCE',      'bump',         'رفع منشور (Bump - لمرة واحدة)',   'إعادة رفع إعلانك إلى مقدمة القائمة مرة واحدة فوراً.',         500,   0, TRUE,  6)
ON CONFLICT (id) DO NOTHING;
