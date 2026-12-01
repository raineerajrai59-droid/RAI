package com.rai.app.domain.engine

import com.rai.app.domain.model.InfluenceTechniqueType

/**
 * Transparent rule definition for the on-device heuristic analysis engine.
 * Every score contribution maps directly to an explicit regex rule and explanation.
 */
data class HeuristicRule(
    val id: String,
    val technique: InfluenceTechniqueType,
    val pattern: Regex,
    val weight: Int,
    val reason: String
)

object InfluenceRuleCatalog {

    val rules: List<HeuristicRule> = listOf(
        // A. URGENCY
        HeuristicRule(
            id = "urg_immediate",
            technique = InfluenceTechniqueType.URGENCY,
            pattern = Regex("""\b(act\s+(now|immediately|fast|quickly)|respond\s+immediately|do\s+this\s+(now|immediately)|right\s+away|without\s+delay|immediately)\b""", RegexOption.IGNORE_CASE),
            weight = 14,
            reason = "Calls for immediate action without pausing"
        ),
        HeuristicRule(
            id = "urg_countdown",
            technique = InfluenceTechniqueType.URGENCY,
            pattern = Regex("""\b(within\s+\d+\s*(seconds?|minutes?|mins?|hours?|hrs?)|in\s+\d+\s*(minutes?|mins?|hours?)|expires?\s+(today|tonight|soon|in\s+\d+)|time\s+is\s+running\s+out|before\s+it'?s\s+too\s+late|final\s+notice|urgent\s+(action|response|notice|alert))\b""", RegexOption.IGNORE_CASE),
            weight = 16,
            reason = "Introduces a short deadline or countdown"
        ),
        HeuristicRule(
            id = "urg_today_deadline",
            technique = InfluenceTechniqueType.URGENCY,
            pattern = Regex("""\b(today\s+only|ends\s+today|by\s+midnight|before\s+the\s+end\s+of\s+today|asap|(invest|join|buy|apply|claim)\s+today)\b""", RegexOption.IGNORE_CASE),
            weight = 12,
            reason = "Emphasizes same-day action or deadline pressure"
        ),

        // B. FEAR-BASED INFLUENCE
        HeuristicRule(
            id = "fear_account_loss",
            technique = InfluenceTechniqueType.FEAR,
            pattern = Regex("""\b(account\s+will\s+be\s+(blocked|suspended|closed|terminated|deactivated|frozen)|will\s+be\s+(suspended|blocked|terminated|frozen)|permanently\s+(blocked|suspended|deleted|banned)|lose\s+access\s+permanently)\b""", RegexOption.IGNORE_CASE),
            weight = 18,
            reason = "Threatens loss of account access"
        ),
        HeuristicRule(
            id = "fear_legal_penalty",
            technique = InfluenceTechniqueType.FEAR,
            pattern = Regex("""\b(legal\s+action|arrest\s+warrant|lawsuit|heavy\s+fine|penalty|prosecution|police\s+case|seized|compromised|unauthorized\s+(login|access|activity)|security\s+breach)\b""", RegexOption.IGNORE_CASE),
            weight = 16,
            reason = "Invokes legal threats, penalties, or security alarm"
        ),
        HeuristicRule(
            id = "fear_loss",
            technique = InfluenceTechniqueType.FEAR,
            pattern = Regex("""\b(you\s+will\s+lose|risk\s+losing|irreversible|severe\s+consequences|avoid\s+penalty)\b""", RegexOption.IGNORE_CASE),
            weight = 12,
            reason = "Highlights negative consequences of inaction"
        ),

        // C. FOMO
        HeuristicRule(
            id = "fomo_miss_out",
            technique = InfluenceTechniqueType.FOMO,
            pattern = Regex("""\b(don'?t\s+miss\s+(out|this(\s+opportunity|\s+chance)?)|last\s+chance|final\s+chance|once\s+in\s+a\s+lifetime|you\s+will\s+regret\s+missing|before\s+it'?s\s+gone|miss\s+this\s+opportunity)\b""", RegexOption.IGNORE_CASE),
            weight = 13,
            reason = "Frames inaction as a regrettable missed opportunity"
        ),
        HeuristicRule(
            id = "fomo_left_behind",
            technique = InfluenceTechniqueType.FOMO,
            pattern = Regex("""\b(don'?t\s+be\s+left\s+behind|everyone\s+else\s+(has|is)|falling\s+behind)\b""", RegexOption.IGNORE_CASE),
            weight = 12,
            reason = "Uses fear of being left behind by peers"
        ),

        // D. SCARCITY
        HeuristicRule(
            id = "scarcity_limited_units",
            technique = InfluenceTechniqueType.SCARCITY,
            pattern = Regex("""\b(only\s+\d+\s+(seats?|spots?|slots?|items?|units?|tickets?)\s+left|limited\s+(stock|seats|slots|availability|spots|offer|time\s+offer)|almost\s+sold\s+out|while\s+(supplies|stocks)\s+last|running\s+low)\b""", RegexOption.IGNORE_CASE),
            weight = 11,
            reason = "Claims restricted supply or time-limited availability"
        ),
        HeuristicRule(
            id = "scarcity_exclusive",
            technique = InfluenceTechniqueType.SCARCITY,
            pattern = Regex("""\b(exclusive\s+(offer|access|invite|invitation|deal)|selected\s+few|invite[- ]only|vip\s+only)\b""", RegexOption.IGNORE_CASE),
            weight = 9,
            reason = "Uses exclusivity framing to heighten perceived value"
        ),

        // E. SOCIAL PRESSURE
        HeuristicRule(
            id = "social_peers",
            technique = InfluenceTechniqueType.SOCIAL_PRESSURE,
            pattern = Regex("""\b(everyone\s+(in\s+your\s+\w+\s+)?(has\s+already|is\s+(already\s+)?doing\s+it|agrees|knows)|your\s+friends\s+(are\s+already|already)|all\s+your\s+(classmates|colleagues|peers))\b""", RegexOption.IGNORE_CASE),
            weight = 14,
            reason = "Applies peer conformity pressure"
        ),
        HeuristicRule(
            id = "social_crowd",
            technique = InfluenceTechniqueType.SOCIAL_PRESSURE,
            pattern = Regex("""\b((millions|thousands|hundreds\s+of\s+thousands)\s+of\s+people\s+(have\s+joined|trust|already)|join\s+(millions|thousands)|most\s+people\s+(choose|agree))\b""", RegexOption.IGNORE_CASE),
            weight = 10,
            reason = "Appeals to large-crowd adoption (bandwagon framing)"
        ),

        // F. AUTHORITY-BASED INFLUENCE (kept calibrated so single neutral mentions stay low)
        HeuristicRule(
            id = "auth_institution",
            technique = InfluenceTechniqueType.AUTHORITY,
            pattern = Regex("""\b(your\s+bank(\s+account)?|bank\s+(security|verification|department)|government\s+(agency|department|notice|mandate)|tax\s+(authority|department)|irs|rbi|cyber\s*(cell|crime|police)|official\s+(notice|warning|compliance)|compliance\s+department|security\s+team)\b""", RegexOption.IGNORE_CASE),
            weight = 9,
            reason = "References institutional, banking, or government authority"
        ),
        HeuristicRule(
            id = "auth_kyc_verification",
            technique = InfluenceTechniqueType.AUTHORITY,
            pattern = Regex("""\b(kyc\s+(update|verification|expired)|mandatory\s+verification|official\s+compliance\s+check)\b""", RegexOption.IGNORE_CASE),
            weight = 11,
            reason = "Combines official compliance terminology with verification demand"
        ),

        // G. GUILT / SHAME & EMOTIONAL PRESSURE
        HeuristicRule(
            id = "emo_guilt_shame",
            technique = InfluenceTechniqueType.GUILT_SHAME_PRESSURE,
            pattern = Regex("""\b(if\s+you\s+really\s+cared|you\s+owe\s+(it|me|us)|don'?t\s+let\s+(me|us)\s+down|how\s+could\s+you|you\s+should\s+be\s+ashamed|shame\s+on\s+you)\b""", RegexOption.IGNORE_CASE),
            weight = 14,
            reason = "Appeals to guilt, obligation, or shame"
        ),
        HeuristicRule(
            id = "emo_urgency_appeal",
            technique = InfluenceTechniqueType.EMOTIONAL_PRESSURE,
            pattern = Regex("""\b(please\s+I\s+beg\s+you|save\s+my\s+life|do\s+this\s+for\s+me\s+right\s+now|don'?t\s+ignore\s+this\s+cry|only\s+you\s+can\s+help|heartbreaking|desperate\s+need|terrifying|devastating)\b""", RegexOption.IGNORE_CASE),
            weight = 12,
            reason = "Uses heightened emotional language"
        ),

        // J. POLITICAL OR IDEOLOGICAL PERSUASION SIGNALS (low calibrated weight — never flags speech as fraud)
        HeuristicRule(
            id = "ideo_framing",
            technique = InfluenceTechniqueType.IDEOLOGICAL_PERSUASION,
            pattern = Regex("""\b(wake\s+up\s+people|mainstream\s+media\s+lies|agenda\s+to\s+control|destroy\s+our\s+(country|culture|values|future)|real\s+patriots|vote\s+for\s+freedom\s+before\s+it'?s\s+gone)\b""", RegexOption.IGNORE_CASE),
            weight = 8,
            reason = "Uses sweeping ideological or identity-aligned framing"
        ),

        // L. SELECTIVE PRESENTATION
        HeuristicRule(
            id = "sel_one_sided",
            technique = InfluenceTechniqueType.SELECTIVE_FRAMING,
            pattern = Regex("""\b(zero\s+downside|no\s+risk\s+whatsoever|the\s+only\s+way|nothing\s+else\s+works|they\s+won'?t\s+tell\s+you\s+about)\b""", RegexOption.IGNORE_CASE),
            weight = 10,
            reason = "Frames one option as having zero trade-offs or hidden facts"
        ),

        // M. UNSUPPORTED CLAIMS
        HeuristicRule(
            id = "unsup_claims",
            technique = InfluenceTechniqueType.UNSUPPORTED_CLAIMS,
            pattern = Regex("""\b(scientifically\s+proven\s+without\s+a\s+doubt|doctors\s+hate\s+this|100%\s+cure|miracle\s+(cure|formula|trick)|secret\s+study\s+proves)\b""", RegexOption.IGNORE_CASE),
            weight = 13,
            reason = "Makes strong causal or scientific claims without verifiable citation"
        ),

        // N. FALSE CERTAINTY
        HeuristicRule(
            id = "cert_absolutes",
            technique = InfluenceTechniqueType.FALSE_CERTAINTY,
            pattern = Regex("""\b(100%\s+(proven|guaranteed|certain|works|safe)|never\s+fails|will\s+definitely\s+(make\s+you|change\s+your)|guaranteed\s+success)\b""", RegexOption.IGNORE_CASE),
            weight = 12,
            reason = "Expresses absolute certainty about uncertain outcomes"
        ),

        // Q. CALL-TO-ACTION PRESSURE
        HeuristicRule(
            id = "cta_engagement_buy",
            technique = InfluenceTechniqueType.CALL_TO_ACTION_PRESSURE,
            pattern = Regex("""\b(buy\s+now|order\s+now|subscribe\s+right\s+now|share\s+this\s+before\s+it'?s\s+deleted|repost\s+immediately|link\s+in\s+bio\s+(now|today)|sign\s+up\s+now)\b""", RegexOption.IGNORE_CASE),
            weight = 8,
            reason = "Directs immediate audience action (purchase, share, or sign-up)"
        ),

        // R. PERSUASIVE STORYTELLING
        HeuristicRule(
            id = "story_transformation",
            technique = InfluenceTechniqueType.PERSUASIVE_STORYTELLING,
            pattern = Regex("""\b(i\s+used\s+to\s+be\s+broke\s+until|changed\s+my\s+life\s+overnight|how\s+i\s+went\s+from\s+\$?\d+\s+to|nobody\s+believed\s+me\s+until)\b""", RegexOption.IGNORE_CASE),
            weight = 9,
            reason = "Uses dramatic personal transformation framing to build persuasion"
        ),

        // S. US-VERSUS-THEM FRAMING
        HeuristicRule(
            id = "us_them_polarize",
            technique = InfluenceTechniqueType.US_VERSUS_THEM,
            pattern = Regex("""\b(us\s+vs\.?\s+them|they\s+want\s+you\s+to\s+stay\s+(poor|silent|afraid)|the\s+elites\s+don'?t\s+want|if\s+you'?re\s+not\s+with\s+us)\b""", RegexOption.IGNORE_CASE),
            weight = 11,
            reason = "Contrasts an in-group against an adversarial out-group"
        ),

        // H. FINANCIAL MANIPULATION SIGNALS
        HeuristicRule(
            id = "fin_guaranteed_returns",
            technique = InfluenceTechniqueType.FINANCIAL_MANIPULATION,
            pattern = Regex("""\b(guaranteed\s+(\d+%?\s*)?(returns?|profits?|income)|risk[- ]free\s+(investment|returns?|profit)|double\s+your\s+money|triple\s+your\s+money|100%\s+guaranteed|\d{2,4}%\s+(returns?|profit)\s+(today|this\s+week|next\s+month|monthly|daily))\b""", RegexOption.IGNORE_CASE),
            weight = 24,
            reason = "Promises unrealistic or guaranteed financial returns"
        ),
        HeuristicRule(
            id = "fin_upfront_fee",
            technique = InfluenceTechniqueType.FINANCIAL_MANIPULATION,
            pattern = Regex("""\b((pay|send|transfer)\s+(a\s+)?(small\s+)?(processing|registration|verification|release|handling)\s+fee|fee\s+to\s+(receive|claim|unlock)|pay\s+to\s+claim)\b""", RegexOption.IGNORE_CASE),
            weight = 22,
            reason = "Requests an upfront fee to unlock a prize or funds"
        ),
        HeuristicRule(
            id = "fin_sensitive_request",
            technique = InfluenceTechniqueType.FINANCIAL_MANIPULATION,
            pattern = Regex("""\b(share\s+(your\s+)?(otp|pin|cvv|password|passcode|bank\s+details)|send\s+(otp|money|gift\s+cards?|crypto|bitcoin|usdt)\s+(now|immediately)?|wire\s+transfer\s+immediately)\b""", RegexOption.IGNORE_CASE),
            weight = 24,
            reason = "Requests sensitive financial credentials, OTPs, or immediate payment"
        ),

        // I. DECEPTIVE COMMUNICATION SIGNALS
        HeuristicRule(
            id = "dec_prize_reward",
            technique = InfluenceTechniqueType.DECEPTIVE_FRAMING,
            pattern = Regex("""\b(congratulations!?\s*(you('ve|\s+have)?\s+won|selected)|you\s+have\s+won\s+(a\s+)?(reward|prize|lottery|iphone|cash|jackpot)|claim\s+your\s+(reward|prize|bonus)\s+(now|here|today))\b""", RegexOption.IGNORE_CASE),
            weight = 18,
            reason = "Uses unsolicited prize or reward claims"
        ),
        HeuristicRule(
            id = "dec_click_verify",
            technique = InfluenceTechniqueType.DECEPTIVE_FRAMING,
            pattern = Regex("""\b(click\s+here\s+(immediately|now|to\s+(verify|complete|claim|unlock|update))|tap\s+the\s+link\s+(below|now)\s+to\s+verify|complete\s+verification\s+(now|immediately)|verify\s+your\s+account\s+(now|immediately|via\s+link))\b""", RegexOption.IGNORE_CASE),
            weight = 16,
            reason = "Directs immediate action through an unverified link or verification prompt"
        ),
        HeuristicRule(
            id = "dec_hidden_conditions",
            technique = InfluenceTechniqueType.DECEPTIVE_FRAMING,
            pattern = Regex("""\b(no\s+questions\s+asked|secret\s+method|banks\s+don'?t\s+want\s+you\s+to\s+know|keep\s+this\s+confidential|do\s+not\s+tell\s+anyone)\b""", RegexOption.IGNORE_CASE),
            weight = 15,
            reason = "Uses secrecy framing or discourages independent verification"
        ),

        // J. SYNTHETIC / TEMPLATE STYLE INDICATORS (low weight, purely informational)
        HeuristicRule(
            id = "syn_boilerplate_cta",
            technique = InfluenceTechniqueType.SYNTHETIC_STYLE_INDICATORS,
            pattern = Regex("""\b(kindly\s+do\s+the\s+needful|dear\s+(valued\s+)?customer,?\s+(your|we)|unlock\s+your\s+full\s+potential\s+today|elevate\s+your\s+financial\s+journey)\b""", RegexOption.IGNORE_CASE),
            weight = 4,
            reason = "Matches generic templated promotional or boilerplate phrasing"
        )
    )
}
