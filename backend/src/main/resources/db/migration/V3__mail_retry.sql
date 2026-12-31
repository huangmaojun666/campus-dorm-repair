alter table notification_task add column attempts integer not null default 0,
    add column next_attempt_at timestamptz not null default now();
create index mail_due on notification_task(next_attempt_at) where send_status <> 'ACKNOWLEDGED';
