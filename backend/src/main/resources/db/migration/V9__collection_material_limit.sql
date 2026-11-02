SET LOCAL search_path TO oripa_mock,pg_catalog;
CREATE OR REPLACE FUNCTION protect_collection_material() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 PERFORM 1 FROM card_grant g WHERE g.grant_id=NEW.grant_id AND g.status='ACTIVE' FOR UPDATE;
 IF NOT FOUND OR EXISTS(SELECT 1 FROM collection_used_material m WHERE m.grant_id=NEW.grant_id)
 OR EXISTS(SELECT 1 FROM collection_active_upgrade a WHERE a.base_grant_id=NEW.grant_id)
 OR NOT EXISTS(SELECT 1 FROM collection_action a WHERE a.action_id=NEW.action_id AND a.kind='UPGRADE' AND (SELECT count(*) FROM collection_material m WHERE m.action_id=a.action_id)<a.material_count) THEN RAISE EXCEPTION 'material is unavailable or preserved base' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
