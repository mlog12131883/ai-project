package com.toss.toy_project.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class PolicyExcerpts {
    public record Passage(String id, String heading, String text) {}

    private PolicyExcerpts() {}

    public static List<Passage> passages(String policy) {
        List<Passage> result = new ArrayList<>();
        String heading = null;
        for (String line : policy.lines().toList()) {
            String value = line.strip();
            if (value.startsWith("https://") || value.startsWith("http://")) {
                continue;
            }
            if (value.matches("#{1,3}\\s+.+")) {
                heading = value.replaceFirst("^#{1,3}\\s+", "");
                continue;
            }
            for (String sentence : value.split("(?<=[.!?。！？])\\s+")) {
                String text = sentence.strip();
                if (!text.isBlank() && text.length() <= 320) {
                    result.add(new Passage("p" + (result.size() + 1), heading, text));
                }
            }
        }
        return List.copyOf(result);
    }

    public static List<Passage> selected(List<Passage> candidates, List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().distinct()
            .flatMap(id -> candidates.stream().filter(passage -> passage.id().equals(id)))
            .limit(2).toList();
    }

    public static List<Passage> matching(List<Passage> candidates, String inquiry) {
        Set<String> terms = pairs(inquiry);
        return candidates.stream()
            .map(passage -> new Match(passage, pairs(passage.text()).stream().filter(terms::contains).count()))
            .filter(match -> match.score() > 0)
            .sorted(Comparator.comparingLong(Match::score).reversed())
            .limit(2).map(Match::passage).toList();
    }

    private static Set<String> pairs(String text) {
        Set<String> pairs = new HashSet<>();
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            for (int i = 0; i + 1 < word.length(); i++) {
                pairs.add(word.substring(i, i + 2));
            }
        }
        return pairs;
    }

    private record Match(Passage passage, long score) {}
}
