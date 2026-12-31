-- Local disposable databases only.
begin;
insert into business_account(id,login_id,password_hash,role,enabled,email)
select md5('demo-'||login)::uuid, login,
       '$2a$10$vdoEtcSZY9QKasodZ5i03uX8Pd5HKpj1/tn.fYK6oz.rWIDmBBKv.',
       role,login<>'disabled',login||'@example.invalid'
from (values ('student','STUDENT'),('other','STUDENT'),('disabled','STUDENT'),
             ('admin','DORM_ADMIN'),('admin2','DORM_ADMIN'),
             ('worker','REPAIR_WORKER'),('worker2','REPAIR_WORKER')) as users(login,role)
on conflict (id) do nothing;

insert into building values (md5('demo-A')::uuid,'A'),(md5('demo-B')::uuid,'B')
on conflict do nothing;
insert into managed_building values (md5('demo-admin')::uuid,md5('demo-A')::uuid),
                                    (md5('demo-admin2')::uuid,md5('demo-B')::uuid)
on conflict do nothing;
insert into repair_location(id,building_id,location_number,location_type)
select md5('demo-'||b||n)::uuid,md5('demo-'||b)::uuid,b||n,t
from (values ('A'),('B')) buildings(b) cross join (values ('101','ROOM'),('Hall','PUBLIC_AREA')) places(n,t)
on conflict do nothing;
commit;
