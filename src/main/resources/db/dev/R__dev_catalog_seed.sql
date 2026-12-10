-- Development sample data (dev profile only; idempotent). Summaries are original text.
INSERT INTO games (slug, name, summary, description, developer_name, publisher_name, release_date, is_mmorpg, status)
VALUES
    ('black-desert', 'Black Desert',
     'A sandbox-flavoured MMORPG with action combat, deep life skills and a large open world.',
     E'Black Desert is an online role-playing game built around real-time combat and a sprawling world.\n\nBeyond fighting, players can gather, craft, trade and run businesses.',
     'Pearl Abyss', 'Pearl Abyss', DATE '2016-03-03', true, 'PUBLISHED'),
    ('stardew-valley', 'Stardew Valley',
     'Inherit a run-down farm, grow crops, befriend the villagers and explore the caves nearby.',
     E'Stardew Valley is a relaxed farming and life simulation game.\n\nSeasons change the crops you can grow, the festivals you can attend and the people you meet.',
     'ConcernedApe', 'ConcernedApe', DATE '2016-02-26', false, 'PUBLISHED'),
    ('hollow-knight', 'Hollow Knight',
     'Explore a vast, ruined insect kingdom in a hand-drawn action adventure with demanding bosses.',
     E'Hollow Knight is a side-scrolling action adventure set in an underground kingdom.\n\nExploration is non-linear: new abilities open up previously unreachable areas.',
     'Team Cherry', 'Team Cherry', DATE '2017-02-24', false, 'PUBLISHED')
ON CONFLICT (slug) DO NOTHING;

INSERT INTO game_genres (game_id, genre_id)
SELECT g.id, ge.id FROM games g JOIN genres ge ON (g.slug, ge.slug) IN (
    ('black-desert', 'mmorpg'), ('black-desert', 'action'),
    ('stardew-valley', 'simulation'), ('stardew-valley', 'rpg'),
    ('hollow-knight', 'action'), ('hollow-knight', 'platformer'))
ON CONFLICT DO NOTHING;

INSERT INTO game_platforms (game_id, platform_id)
SELECT g.id, p.id FROM games g JOIN platforms p ON (g.slug, p.slug) IN (
    ('black-desert', 'pc'), ('black-desert', 'ps5'), ('black-desert', 'xbox-series'),
    ('stardew-valley', 'pc'), ('stardew-valley', 'switch'), ('stardew-valley', 'android'),
    ('hollow-knight', 'pc'), ('hollow-knight', 'switch'))
ON CONFLICT DO NOTHING;

INSERT INTO tags (slug, name) VALUES
    ('open-world', 'Open world'), ('crafting', 'Crafting'), ('co-op', 'Co-op'), ('metroidvania', 'Metroidvania')
ON CONFLICT (slug) DO NOTHING;

INSERT INTO game_tags (game_id, tag_id)
SELECT g.id, t.id FROM games g JOIN tags t ON (g.slug, t.slug) IN (
    ('black-desert', 'open-world'), ('black-desert', 'crafting'),
    ('stardew-valley', 'crafting'), ('stardew-valley', 'co-op'),
    ('hollow-knight', 'metroidvania'))
ON CONFLICT DO NOTHING;

INSERT INTO game_patches (game_id, version, title, released_at)
SELECT g.id, v.version, 'Sample patch', v.released_at
FROM games g
JOIN (VALUES ('2026-10', DATE '2026-10-01'), ('2026-11', DATE '2026-11-01'), ('2026-12', DATE '2026-12-01'))
    AS v (version, released_at) ON true
WHERE g.slug = 'black-desert'
ON CONFLICT (game_id, version) DO NOTHING;
