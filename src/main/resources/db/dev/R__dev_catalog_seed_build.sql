-- Development sample data for builds and recipes (dev profile only; idempotent).
-- The file name sorts after R__dev_catalog_seed.sql on purpose: repeatable migrations run in description order
-- and this script needs the sample game and its patches. All content below is original sample text.

-- A sample author that cannot log in (the hash is not a valid bcrypt hash)
INSERT INTO users (username, email, password_hash, email_verified, status)
VALUES ('seed_user', 'seed_user@seed.invalid', '!seed-account-cannot-log-in', true, 'ACTIVE')
ON CONFLICT DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, 1 FROM users u WHERE u.username = 'seed_user'
ON CONFLICT DO NOTHING;

-- Character classes of Black Desert
INSERT INTO game_classes (game_id, slug, name, sort_order)
SELECT g.id, c.slug, c.name, c.sort_order
FROM games g
JOIN (VALUES
    ('warrior', 'Warrior', 10), ('ranger', 'Ranger', 20), ('sorceress', 'Sorceress', 30),
    ('berserker', 'Berserker', 40), ('tamer', 'Tamer', 50), ('musa', 'Musa', 60),
    ('maehwa', 'Maehwa', 70), ('valkyrie', 'Valkyrie', 80), ('kunoichi', 'Kunoichi', 90),
    ('ninja', 'Ninja', 100), ('wizard', 'Wizard', 110), ('witch', 'Witch', 120),
    ('dark-knight', 'Dark Knight', 130), ('striker', 'Striker', 140)
) AS c (slug, name, sort_order) ON true
WHERE g.slug = 'black-desert'
ON CONFLICT (game_id, slug) DO NOTHING;

-- Sample builds (the score is only sample data for sorting; real votes add to it)
INSERT INTO builds (game_id, author_id, patch_id, class_id, title, slug, playstyle, summary, content,
                    description_md, score, marked_outdated, created_at, updated_at)
SELECT g.id, (SELECT id FROM users WHERE username = 'seed_user'), p.id, c.id,
       v.title, v.slug, v.playstyle, v.summary, v.content::jsonb, v.description_md, v.score, v.outdated,
       now() - (v.age_days || ' days')::interval, now() - (v.age_days || ' days')::interval
FROM games g
JOIN (VALUES
    ('warrior', '2026-12', 'Sample: Warrior opener for solo grinding', 'sample-warrior-solo-grinding', 'PVE',
     'A short sample build for steady solo grinding.',
     '{"equipment":[{"slot":"Main hand","item":"Sample sword","notes":"Any upgrade level"},{"slot":"Armor","item":"Sample plate set","notes":"Sample note"}],"skills":[{"name":"Sample slash","level":5,"notes":"Opener"},{"name":"Sample guard","level":3,"notes":"Use between packs"}],"stats":[{"name":"Attack","value":"60%"},{"name":"Defense","value":"40%"}]}',
     E'This is **sample** content for development.\n\n- Pull a small pack\n- Open with the first skill\n- Reset and repeat', 14, false, 1),
    ('ranger', '2026-12', 'Sample: Ranger ranged damage basics', 'sample-ranger-ranged-basics', 'PVE',
     'Sample build about keeping distance.',
     '{"equipment":[{"slot":"Main hand","item":"Sample bow","notes":""},{"slot":"Boots","item":"Sample light boots","notes":"For mobility"}],"skills":[{"name":"Sample volley","level":4,"notes":""},{"name":"Sample roll","level":2,"notes":"Dodge"}],"stats":[{"name":"Attack","value":"70%"},{"name":"Speed","value":"30%"}]}',
     E'Sample text. Stay at range and **kite** the target.', 9, false, 2),
    ('sorceress', '2026-11', 'Sample: Sorceress burst rotation', 'sample-sorceress-burst-rotation', 'PVP',
     'Sample burst rotation for small skirmishes.',
     '{"equipment":[{"slot":"Main hand","item":"Sample staff","notes":"Sample"}],"skills":[{"name":"Sample bolt","level":5,"notes":"Start here"},{"name":"Sample step","level":3,"notes":"Reposition"}],"stats":[{"name":"Attack","value":"80%"},{"name":"Defense","value":"20%"}]}',
     E'Sample rotation:\n\n1. Bolt\n2. Step\n3. Bolt again', 6, false, 12),
    ('berserker', '2026-11', 'Sample: Berserker raid support notes', 'sample-berserker-raid-notes', 'RAID',
     'Sample notes for a raid setting.',
     '{"equipment":[{"slot":"Main hand","item":"Sample axe","notes":""},{"slot":"Ring","item":"Sample ring","notes":"Resist focus"}],"skills":[{"name":"Sample roar","level":4,"notes":"Group buff"}],"stats":[{"name":"Attack","value":"50%"},{"name":"Defense","value":"50%"}]}',
     E'Sample raid text. Use the buff **before** the boss phase starts.', 4, false, 20),
    ('musa', '2026-10', 'Sample: Musa leveling path', 'sample-musa-leveling-path', 'PVE',
     'An older sample leveling path.',
     '{"equipment":[{"slot":"Main hand","item":"Sample blade","notes":""}],"skills":[{"name":"Sample dash","level":3,"notes":""}],"stats":[{"name":"Attack","value":"55%"},{"name":"Speed","value":"45%"}]}',
     E'This sample was written for an older patch.', 11, false, 45),
    ('valkyrie', '2026-10', 'Sample: Valkyrie guard-first approach', 'sample-valkyrie-guard-first', 'PVP',
     'Sample defensive build, marked outdated.',
     '{"equipment":[{"slot":"Off hand","item":"Sample shield","notes":""}],"skills":[{"name":"Sample bash","level":2,"notes":""}],"stats":[{"name":"Defense","value":"70%"},{"name":"Attack","value":"30%"}]}',
     E'Sample text for an **outdated** build.', 2, true, 60),
    ('witch', '2026-12', 'Sample: Witch area control', 'sample-witch-area-control', 'PVE',
     'Sample build about controlling space.',
     '{"equipment":[{"slot":"Main hand","item":"Sample wand","notes":""}],"skills":[{"name":"Sample zone","level":4,"notes":"Place early"}],"stats":[{"name":"Attack","value":"65%"},{"name":"Defense","value":"35%"}]}',
     E'Sample text. Place the zone before the pack arrives.', 8, false, 3),
    ('dark-knight', '2026-12', 'Sample: Dark Knight raid starter', 'sample-dark-knight-raid-starter', 'RAID',
     'Sample starter build for raids.',
     '{"equipment":[{"slot":"Main hand","item":"Sample greatsword","notes":""},{"slot":"Armor","item":"Sample dark set","notes":""}],"skills":[{"name":"Sample drain","level":5,"notes":"Sustain"},{"name":"Sample slam","level":4,"notes":"Burst"}],"stats":[{"name":"Attack","value":"60%"},{"name":"Defense","value":"40%"}]}',
     E'Sample raid starter. Keep **sustain** up.', 5, false, 5)
) AS v (class_slug, patch_version, title, slug, playstyle, summary, content, description_md, score, outdated, age_days)
    ON true
JOIN game_classes c ON c.game_id = g.id AND c.slug = v.class_slug
JOIN game_patches p ON p.game_id = g.id AND p.version = v.patch_version
WHERE g.slug = 'black-desert'
  AND NOT EXISTS (SELECT 1 FROM builds b WHERE b.game_id = g.id AND b.slug = v.slug);

-- Sample recipes
INSERT INTO recipes (game_id, author_id, patch_id, item_name, slug, profession, required_level, ingredients,
                     steps_md, score, created_at, updated_at)
SELECT g.id, (SELECT id FROM users WHERE username = 'seed_user'), p.id,
       v.item_name, v.slug, v.profession, v.required_level, v.ingredients::jsonb, v.steps_md, v.score,
       now() - (v.age_days || ' days')::interval, now() - (v.age_days || ' days')::interval
FROM games g
JOIN (VALUES
    ('2026-12', 'Sample healing draught', 'sample-healing-draught', 'Alchemy', 10,
     '[{"name":"Sample herb","quantity":5},{"name":"Sample spring water","quantity":2}]',
     E'Sample steps:\n\n1. Combine the herbs\n2. Add the water\n3. Heat gently', 7, 2),
    ('2026-12', 'Sample hearty stew', 'sample-hearty-stew', 'Cooking', 1,
     '[{"name":"Sample meat","quantity":3},{"name":"Sample root vegetable","quantity":4},{"name":"Sample broth","quantity":1}]',
     E'Sample steps. **Simmer** until done.', 5, 6),
    ('2026-11', 'Sample iron ingot', 'sample-iron-ingot', 'Processing', NULL,
     '[{"name":"Sample iron ore","quantity":10}]',
     E'Heat the ore in a sample furnace.', 3, 25),
    ('2026-10', 'Sample sturdy belt', 'sample-sturdy-belt', 'Crafting', 25,
     '[{"name":"Sample leather","quantity":6},{"name":"Sample thread","quantity":2},{"name":"Sample buckle","quantity":1}]',
     E'Sample steps for an older patch.', 1, 50)
) AS v (patch_version, item_name, slug, profession, required_level, ingredients, steps_md, score, age_days) ON true
JOIN game_patches p ON p.game_id = g.id AND p.version = v.patch_version
WHERE g.slug = 'black-desert'
  AND NOT EXISTS (SELECT 1 FROM recipes r WHERE r.game_id = g.id AND r.slug = v.slug);
