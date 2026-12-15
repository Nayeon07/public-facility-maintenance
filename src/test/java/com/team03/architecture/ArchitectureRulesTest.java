package com.team03.architecture;

import com.team03.inspection.RiskEvaluation;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.equivalentTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * 아키텍처 규칙 자동 검증 (Layered + Partitioned).
 *
 * <pre>
 * presentation ──▶ inspection · assignment · maintenance ──▶ domain
 *                   assignment ──▶ inspection.RiskEvaluation (DIP 포트)
 * </pre>
 *
 * 제품 코드만 검사한다. 테스트 코드는 여러 파티션을 함께 조립하므로 제외한다.
 */
@AnalyzeClasses(packages = "com.team03", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureRulesTest {

    private static final String DOMAIN = "com.team03.domain..";
    private static final String INSPECTION = "com.team03.inspection..";
    private static final String ASSIGNMENT = "com.team03.assignment..";
    private static final String MAINTENANCE = "com.team03.maintenance..";
    private static final String PRESENTATION = "com.team03.presentation..";

    @ArchTest
    static final ArchRule 도메인은_어느_상위_계층도_모른다 =
            noClasses().that().resideInAPackage(DOMAIN)
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(INSPECTION, ASSIGNMENT, MAINTENANCE, PRESENTATION)
                    .because("도메인 계층은 맨 아래 계층이라 위쪽을 몰라야 한다 (Layered)");

    @ArchTest
    static final ArchRule UC03_점검은_다른_파티션을_모른다 =
            noClasses().that().resideInAPackage(INSPECTION)
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(ASSIGNMENT, MAINTENANCE, PRESENTATION)
                    .because("UC03은 위험도 산정을 RiskEvaluation 인터페이스로만 부른다 (Partitioned, DIP)");

    @ArchTest
    static final ArchRule UC05_유지보수는_다른_파티션을_모른다 =
            noClasses().that().resideInAPackage(MAINTENANCE)
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(INSPECTION, ASSIGNMENT, PRESENTATION)
                    .because("UC05는 공유 도메인(TaskLedger, WorkItem)으로만 다른 유스케이스와 이어진다 (Partitioned)");

    @ArchTest
    static final ArchRule UC04_배정은_UC03의_포트만_안다 =
            noClasses().that().resideInAPackage(ASSIGNMENT)
                    .should().dependOnClassesThat(
                            resideInAPackage(INSPECTION).and(not(equivalentTo(RiskEvaluation.class))))
                    .orShould().dependOnClassesThat().resideInAnyPackage(MAINTENANCE, PRESENTATION)
                    .because("UC04가 UC03에서 아는 것은 자신이 구현하는 RiskEvaluation 하나뿐이다 (DIP)");

    @ArchTest
    static final ArchRule 표현_계층은_아무도_참조하지_않는다 =
            noClasses().that().resideOutsideOfPackage(PRESENTATION)
                    .should().dependOnClassesThat().resideInAPackage(PRESENTATION)
                    .because("REST · 화면은 맨 위 계층이라 교체해도 아래 계층이 바뀌지 않아야 한다 (Layered)");

    @ArchTest
    static final ArchRule 패키지_사이에_순환_의존이_없다 =
            slices().matching("com.team03.(*)..")
                    .should().beFreeOfCycles();
}
