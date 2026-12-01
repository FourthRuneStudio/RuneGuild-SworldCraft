package com.fourthrunestudio.jobs;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Random;
import java.util.UUID;

final class JobsProgress {
    static final ZoneId QUEST_ZONE = ZoneId.of("Europe/Paris");

    final EnumMap<Job, Progress> jobs = new EnumMap<>(Job.class);
    String date = "";
    List<Quest> quests = new ArrayList<>();
    long unpaid;

    Progress get(Job job) {
        return jobs.computeIfAbsent(job, ignored -> new Progress());
    }

    void rollDay(UUID player, LocalDate today) {
        if (today.toString().equals(date)) return;
        date = today.toString();
        Random random = new Random(player.getMostSignificantBits() ^ player.getLeastSignificantBits()
            ^ (today.toEpochDay() * 0x9E3779B97F4A7C15L));
        var primary = new ArrayList<Quest>();
        var additional = new ArrayList<Quest>();
        for (Job job : Job.values()) {
            List<Integer> unlocked = new ArrayList<>();
            for (int i = 0; i < job.rules.size(); i++) {
                if (job.rules.get(i).level() <= get(job).level) unlocked.add(i);
            }
            Collections.shuffle(unlocked, random);
            for (int slot = 0; slot < 2; slot++) {
                int rule = unlocked.get(slot % unlocked.size());
                int tier = job.rules.get(rule).level() / 5;
                int target = job.questSize + slot * Math.max(1, job.questSize / 2);
                var quest = new Quest(job, rule, target, 18 + tier * 8 + slot * 10);
                (slot == 0 ? primary : additional).add(quest);
            }
        }
        Collections.shuffle(additional, random);
        primary.addAll(additional.subList(0, Job.DAILY_LIMIT - Job.values().length));
        Collections.shuffle(primary, random);
        quests = primary;
    }

    int award(Job job, int index) {
        var rule = job.rules.get(index);
        var progress = get(job);
        if (progress.level < rule.level()) return 0;
        int gained = 0;
        if (progress.level < Job.MAX_LEVEL) {
            // Fixed-point XP keeps fractional bonuses fair even on low-tier resources.
            gained = rule.xp() * (100 + Job.bonusPercent(progress.level));
            progress.xp += gained;
            while (progress.level < Job.MAX_LEVEL && progress.xp >= job.xpRequired(progress.level) * 100) {
                progress.xp -= job.xpRequired(progress.level) * 100;
                progress.level++;
                if (progress.level % 5 == 0) unpaid += Job.milestoneReward(progress.level);
            }
            if (progress.level == Job.MAX_LEVEL) progress.xp = 0;
        }
        for (Quest quest : quests) {
            if (quest.job == job && quest.rule == index && quest.done < quest.target) quest.done++;
        }
        return gained;
    }

    static final class Progress {
        int level = 1;
        int xp;
    }

    static final class Quest {
        final Job job;
        final int rule;
        final int target;
        final int reward;
        int done;
        boolean claimed;

        Quest(Job job, int rule, int target, int reward) {
            this.job = job;
            this.rule = rule;
            this.target = target;
            this.reward = reward;
        }
    }
}
