begin;
insert into business_account(id,login_id,password_hash,role)
select md5('load-'||i)::uuid,'load'||i,password_hash,'STUDENT'
from generate_series(1,30) i cross join business_account where login_id='student'
on conflict (id) do nothing;

insert into work_order(order_no,reporter_id,location_id,building_name_at_report,location_number_at_report,
    location_type_at_report,category,description,status,source,created_at,updated_at,submission_key)
select 'LOAD-'||i,md5('load-'||(1+(i-1)%30))::uuid,md5('demo-A101')::uuid,
    'A','A101','ROOM','其他','压测工单','PENDING_INTAKE','SELF_SERVICE',
    now()-i*interval '1 minute',now()-i*interval '1 minute','load-'||i
from generate_series(1,10000) i on conflict (order_no) do nothing;

insert into repair_round(id,order_no,round_no)
select gen_random_uuid(),order_no,1 from work_order where order_no like 'LOAD-%'
on conflict (order_no,round_no) do nothing;
commit;
analyze;
