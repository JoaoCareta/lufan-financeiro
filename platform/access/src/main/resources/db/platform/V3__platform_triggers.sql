delimiter $$

create trigger access_audit_append_only_delete before delete on access_audit for each row
signal sqlstate '45000' set message_text = 'O histórico só aceita inclusão'$$

-- A negativa repetida soma na linha que já existe: só o contador e a hora da última mudam, e só para mais.
create trigger access_audit_append_only_update before update on access_audit for each row
begin
  if not (old.result = 'denied'
    and new.occurrences > old.occurrences
    and new.last_at is not null
    and new.id = old.id
    and new.occurred_at = old.occurred_at
    and new.actor = old.actor
    and new.issuer = old.issuer
    and new.actor_name <=> old.actor_name
    and new.group_id <=> old.group_id
    and new.company_id <=> old.company_id
    and new.action = old.action
    and new.target = old.target
    and new.result = old.result
    and new.reason = old.reason
    and new.ip <=> old.ip
    and new.correlation = old.correlation) then
    signal sqlstate '45000' set message_text = 'O histórico só aceita inclusão';
  end if;
end$$

create trigger removed_record_append_only_delete before delete on removed_record for each row
signal sqlstate '45000' set message_text = 'O histórico só aceita inclusão'$$

create trigger removed_record_append_only_update before update on removed_record for each row
signal sqlstate '45000' set message_text = 'O histórico só aceita inclusão'$$

create trigger access_profile_right_company before insert on access_profile_right for each row
set new.company_id = (select company_id from access_profile where id = new.profile_id)$$

delimiter ;
