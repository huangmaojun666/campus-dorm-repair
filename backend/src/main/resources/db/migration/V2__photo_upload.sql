create table photo_upload (
    id uuid primary key,
    uploaded_by uuid not null references business_account(id),
    purpose varchar(16) not null check (purpose in ('FAULT_PHOTO','RESULT_PHOTO')),
    media_type varchar(16) not null,
    byte_count bigint not null check (byte_count between 1 and 5242880),
    expires_at timestamptz not null default now() + interval '24 hours'
);
create index photo_expiry on photo_upload(expires_at);
create index attachment_order on attachment(order_no);
