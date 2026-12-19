-- Cards created before login existed all have the placeholder owner that ccards.default-owner-id used to
-- assign. Give them to the first registered active user: an unverified sign-up may not be the person
-- who owns the cards. With no active user they stay with the placeholder (and nobody sees them).
-- One-off: no code writes the placeholder any more.
update loyalty_card
set owner_id = (select id from users where status = 'ACTIVE' order by created_at, id limit 1)
where owner_id = '00000000-0000-0000-0000-000000000001'
  and exists (select 1 from users where status = 'ACTIVE');
