-- One membership row per user per team, one standup per user per team per day,
-- one daily summary per team per day and one weekly summary per team per week.
ALTER TABLE team_members ADD CONSTRAINT uk_team_members_team_user UNIQUE (team_id, user_id);
ALTER TABLE standups ADD CONSTRAINT uk_standups_team_user_date UNIQUE (team_id, user_id, date);
ALTER TABLE standup_summaries ADD CONSTRAINT uk_standup_summaries_team_date UNIQUE (team_id, date);
ALTER TABLE weekly_summaries ADD CONSTRAINT uk_weekly_summaries_team_week UNIQUE (team_id, week_start_date);
