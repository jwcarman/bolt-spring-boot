-- For applications that create their tables without Liquibase. TEXT is the type to change for a
-- database that lacks it, such as Oracle (CLOB).

CREATE TABLE slack_bot (
    client_id      VARCHAR(64) NOT NULL,
    enterprise_id  VARCHAR(64) NOT NULL,
    team_id        VARCHAR(64) NOT NULL,
    data           TEXT NOT NULL,
    CONSTRAINT pk_slack_bot PRIMARY KEY (client_id, enterprise_id, team_id)
);

CREATE TABLE slack_installer (
    client_id      VARCHAR(64) NOT NULL,
    enterprise_id  VARCHAR(64) NOT NULL,
    team_id        VARCHAR(64) NOT NULL,
    user_id        VARCHAR(64) NOT NULL,
    data           TEXT NOT NULL,
    CONSTRAINT pk_slack_installer PRIMARY KEY (client_id, enterprise_id, team_id, user_id)
);
