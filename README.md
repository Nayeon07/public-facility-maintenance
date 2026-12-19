# Public Facility Maintenance

공공시설의 점검 결과를 바탕으로 위험도와 우선순위를 평가하고, 유지보수 작업의 배정부터 처리 결과 보고까지 관리하는 시스템입니다.

## 프로젝트 목표

- 시설 점검 결과와 유지보수 작업을 연결하여 전체 처리 과정을 추적합니다.
- 동일한 평가 기준과 상태 변경 규칙을 적용하여 작업 관리의 일관성과 무결성을 확보합니다.
- 담당자의 부서, 업무량, 휴무일 및 당일 반려 이력을 반영하여 적절한 유지보수 담당자를 추천합니다.

## 주요 흐름

1. 시설 관리자가 시설 점검 결과를 등록합니다.
2. 문제가 발견되면 유지보수 작업과 세부 작업을 생성합니다.
3. 시스템이 세부 작업별 위험도와 우선순위를 평가합니다.
4. 배정자가 추천 후보 중 유지보수 담당자를 배정합니다.
5. 유지보수 담당자가 작업을 수락하고 수행한 뒤 처리 결과를 보고합니다.
6. 시설 관리자가 처리 결과를 검토하며, Non-Pass인 경우 후속 작업을 생성합니다.

## 담당 영역

| 담당자 | 담당 Use Case | 주요 내용 |
| --- | --- | --- |
| 김진솔 | UC03 시설 점검 등록 | 점검 결과 등록, 문제 신고, 유지보수 결과 검토 |
| 곽경민 | UC04 위험도 평가 및 배정 | 위험도·우선순위 산정, 후보 추천, 담당자 배정 |
| 김나연 | UC05 유지보수 처리 | 배정 수락·반려, 작업 시작, 처리 결과 보고 |

## 핵심 품질 속성

- **추적 가능성:** 점검 결과부터 위험도 평가, 배정, 수행 및 검토까지의 이력을 확인할 수 있어야 합니다.
- **일관성 및 무결성:** 동일한 조건에는 동일한 규칙을 적용하고, 허용되지 않은 작업 상태 변경과 중복 처리를 방지해야 합니다.

## 개발 환경

- Java 17
- Gradle 8.5
- Spring Boot 3.5.16
- JUnit 5
- IntelliJ IDEA

핵심 도메인 모델은 Spring에 의존하지 않는 순수 Java로 유지하고, Spring Boot REST 계층에서 HTTP 요청과 응답을 처리합니다. 데이터는 별도 DB 없이 메모리에 저장합니다.

## 패키지 구성

```text
com.team03
├─ domain          # 공통 도메인 모델과 상태·판정 값
├─ inspection      # UC03 시설 점검 등록
├─ assignment      # UC04 위험도 평가 및 배정
├─ maintenance     # UC05 유지보수 처리
└─ presentation    # Spring Boot 설정, REST API와 요청·응답 DTO
```

구현 과정에서 통합 DCD에 정의된 클래스 이름, 메서드와 매개변수를 공통 계약으로 사용합니다.

## 문서

- [사용자 매뉴얼](docs/USER_MANUAL.md)
- [시스템 설치 및 운영 매뉴얼](docs/INSTALLATION_OPERATION_MANUAL.md)
- [API 테스트 가이드](docs/API_TEST_GUIDE.md)

## 빌드 및 실행

Windows:

```powershell
.\gradlew.bat clean test
.\gradlew.bat performanceTest bootJar
.\gradlew.bat bootRun
```

macOS 또는 Linux:

```shell
./gradlew clean test
./gradlew performanceTest bootJar
./gradlew bootRun
```

서버 기본 포트는 `8080`이며 `SERVER_PORT` 환경변수로 변경할 수 있습니다.

```shell
curl http://localhost:8080/actuator/health
```

### 웹 시연 화면

별도 프론트엔드 빌드 없이 다음 주소에서 전체 업무 흐름을 시연할 수 있습니다.

- 로컬 실행: `http://localhost:8080/`
- EC2 배포 서버: `http://52.78.64.146:8080/`

- 시설 관리자: 정상 점검 또는 보수 필요 문제 등록
- 배정자: 위험도 확인, 부서 지정, 후보 추천 및 담당자 배정
- 유지보수 담당자: 배정 수락·반려, 작업 시작, 완료 보고
- 시설 관리자: 처리 결과 PASS / Non-Pass 검토

웹 화면은 Spring Boot 정적 리소스로 제공되며 기존 REST API를 그대로 사용합니다.

실행 JAR는 `build/libs/public-facility-maintenance-1.0-SNAPSHOT.jar`에 생성됩니다.

팀 테스트용 엔드포인트, 초기 데이터와 전체 호출 순서는 [API 테스트 가이드](docs/API_TEST_GUIDE.md)를 참고합니다.

### 배포 서버 확인

최종 애플리케이션은 Java 17이 설치된 AWS EC2에서 Spring Boot 실행 JAR로 동작합니다. 사용자는 별도의 AWS 콘솔 또는 SSH 권한 없이 공개 웹 주소와 API를 이용할 수 있습니다.

```shell
curl http://52.78.64.146:8080/actuator/health
```

로컬 설치와 실행 JAR 검증 방법은 [시스템 설치 및 운영 매뉴얼](docs/INSTALLATION_OPERATION_MANUAL.md)을 참고합니다.

## 검증

- `test`: 단위·통합·동시성 테스트를 실행합니다.
- `performanceTest`: 순수 Java 도메인 계층의 대량 처리 기준 성능을 별도로 측정합니다.

Windows:

```powershell
.\gradlew.bat performanceTest
```

macOS 또는 Linux:

```shell
./gradlew performanceTest
```

성능 테스트는 신고 1,000건의 위험도 산정·정렬과 유지보수 작업 500건의 배정·완료 보고를 측정합니다.
출력되는 처리 시간과 처리량은 네트워크와 데이터베이스가 없는 현재 도메인 계층의 회귀 기준이며,
향후 서버를 도입하면 API 응답 시간과 동시 사용자 부하를 별도로 검증해야 합니다.
