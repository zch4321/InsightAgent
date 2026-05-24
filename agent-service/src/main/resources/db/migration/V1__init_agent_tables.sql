create table if not exists conversation
(
    id       varchar(255) primary key,
    userId   varchar(255) not null,
    name     varchar(255) not null,
    messages jsonb        not null
);

create index if not exists idx_conversation_user_id on conversation (userId);
