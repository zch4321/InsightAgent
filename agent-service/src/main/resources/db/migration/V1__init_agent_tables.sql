drop table if exists conversation cascade;
create table conversation
(
    id       varchar(255) primary key,
    userId   varchar(255) not null,
    name     varchar(255) not null,
    messages jsonb        not null
);

create index idx_conversation_user_id on conversation (userId);