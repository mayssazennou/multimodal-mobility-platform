package ma.mobility.pricing;

import org.springframework.data.jpa.repository.JpaRepository;

interface PricingRuleRepository extends JpaRepository<PricingRule, String> { }
