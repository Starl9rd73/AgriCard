-- DEMO ONLY. Fictional identities, public demo credentials. Import ONLY into a new empty database.
BEGIN;
DO $$ BEGIN IF EXISTS(SELECT 1 FROM app_users) THEN RAISE EXCEPTION 'Refusing demo import: app_users is not empty'; END IF; END $$;
INSERT INTO permission_groups(id,name,description) VALUES (1,'Chăm sóc nhà kính','Điều khiển nhà kính A, xem vườn rau B'),(2,'Chăm sóc vườn rau','Điều khiển vườn rau B, xem vườn cây C'),(3,'Giám sát','Chỉ xem cả ba area');
INSERT INTO areas(id,name,description) VALUES (1,'Nhà kính A','Rau sạch • 1.200 m²'),(2,'Vườn rau B','Canh tác ngoài trời • 2.000 m²'),(3,'Vườn cây C','Cây ăn quả • 3.500 m²');
INSERT INTO permission_entries VALUES (1,1,'VIEW'),(1,1,'PUMP'),(1,1,'LIGHT'),(1,1,'AUTO'),(1,2,'VIEW'),(2,2,'VIEW'),(2,2,'PUMP'),(2,2,'LIGHT'),(2,2,'AUTO'),(2,3,'VIEW'),(3,1,'VIEW'),(3,2,'VIEW'),(3,3,'VIEW');
INSERT INTO app_users(id,username,password_hash,full_name,role) VALUES(1,'admin','$2a$11$3.PSR2i946Y75Hw/zBLq2um.LaIBfrmJcxGRFJ/imaYJRWnQJ8dfi','Quản trị viên','ADMIN');
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(2,'nv01','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Nguyễn Minh An','NV',1);
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(3,'nv02','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Trần Văn Bình','NV',2);
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(4,'nv03','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Phạm Ngọc Lan','NV',3);
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(5,'nv04','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Lê Thu Hà','NV',1);
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(6,'nv05','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Hoàng Đức Nam','NV',2);
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(7,'nv06','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Vũ Mai Anh','NV',3);
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(8,'nv07','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Bùi Quang Huy','NV',1);
INSERT INTO app_users(id,username,password_hash,full_name,role,group_id) VALUES(9,'nv08','$2a$11$g2/AIBj1rsUtltGvEjgPMey8jeJK72ejogRPfKBTrSIs7Nij/RxDy','Đỗ Thanh Tâm','NV',2);
INSERT INTO devices(area_id,name,type) SELECT a.id,v.name,v.type FROM areas a CROSS JOIN (VALUES ('Bơm tưới','PUMP'),('Đèn trồng cây','LIGHT')) AS v(name,type);
INSERT INTO sensors(area_id,type,unit) SELECT a.id,v.type,v.unit FROM areas a CROSS JOIN (VALUES ('TEMP','°C'),('HUMIDITY','%'),('SOIL','%'),('LIGHT','lux')) AS v(type,unit);
SELECT setval(pg_get_serial_sequence('app_users','id'),(SELECT max(id) FROM app_users));
SELECT setval(pg_get_serial_sequence('areas','id'),(SELECT max(id) FROM areas));
SELECT setval(pg_get_serial_sequence('permission_groups','id'),(SELECT max(id) FROM permission_groups));
COMMIT;
-- Run scripts/Seed-Demo.ps1 AFTER starting the backend and simulator.
-- It encrypts PIN 123456 with this installation's random AES key, provisions real applet instances, and verifies JPEG readback.
-- SQL alone cannot recreate Java Card EEPROM; no machine-specific key or old EEPROM is committed.
