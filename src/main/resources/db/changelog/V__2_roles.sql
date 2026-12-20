--liquibase formatted sql

--changeset drivefleet:2-roles
insert into role (name) values ('ADMIN'), ('MANAGER'), ('DRIVER');
