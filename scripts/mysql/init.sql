-- One MySQL server, two schemas, two users: each service can only touch its own data.
-- Run once as root:   mysql -u root -p < scripts/mysql/init.sql
-- Change the passwords here AND in core-service/.env + insight-service/.env.
-- Note: in production, use a separate migration user (DDL) and a runtime user (DML only).

CREATE DATABASE IF NOT EXISTS specmatch_core CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS specmatch_insight CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'specmatch_core_app'@'%' IDENTIFIED BY 'change-me-core';
CREATE USER IF NOT EXISTS 'specmatch_insight_app'@'%' IDENTIFIED BY 'change-me-insight';

GRANT ALL PRIVILEGES ON specmatch_core.* TO 'specmatch_core_app'@'%';
GRANT ALL PRIVILEGES ON specmatch_insight.* TO 'specmatch_insight_app'@'%';

FLUSH PRIVILEGES;
