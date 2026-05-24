create table if not exists user_account
(
    user_id             varchar(36) primary key,
    username            varchar(32)  not null unique,
    password_hash       varchar(255) not null,
    monthly_token_limit bigint       not null,
    used_tokens         bigint       not null default 0,
    created_at          timestamptz  not null default now(),
    updated_at          timestamptz  not null default now(),
    constraint chk_user_account_token_limit check (monthly_token_limit >= 0),
    constraint chk_user_account_used_tokens check (used_tokens >= 0)
);


