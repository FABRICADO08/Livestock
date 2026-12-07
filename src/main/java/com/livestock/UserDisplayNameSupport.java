package com.livestock;

import java.util.regex.Pattern;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/** Shared user display-name lookup for API controllers. */
final class UserDisplayNameSupport {

    private UserDisplayNameSupport() {
    }

    static String resolve(MongoTemplate mongoTemplate, String email) {
        if (email == null || email.isBlank()) {
            return email;
        }
        Pattern exact = Pattern.compile("^" + Pattern.quote(email.trim()) + "$", Pattern.CASE_INSENSITIVE);
        return mongoTemplate.find(new Query(Criteria.where("email").regex(exact)), User.class).stream()
                .map(User::getName)
                .filter(name -> name != null && !name.isBlank())
                .findFirst()
                .orElse(email);
    }
}
