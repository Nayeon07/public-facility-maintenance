# 공공시설 점검·유지보수 관리 시스템 설치 및 운영 매뉴얼

이 문서는 공개 배포 서버를 이용하거나, 저장소의 소스 코드로 동일한 시스템을 로컬에 설치하여 기능과 테스트 결과를 확인하는 방법을 설명합니다. 공개 서버 이용에는 AWS 콘솔이나 EC2 SSH 접근 권한이 필요하지 않습니다.

## 1. 실행 방법 선택

### 1.1 공개 배포 서버에서 확인

별도 설치 없이 다음 주소에 접속합니다.

- 웹 화면: `http://52.78.64.146:8080/`
- 상태 확인: `http://52.78.64.146:8080/actuator/health`

상태 확인 주소에서 다음 응답이 반환되면 애플리케이션이 정상적으로 실행 중입니다.

```json
{"status":"UP"}
```

웹 화면의 역할별 사용 방법은 [사용자 매뉴얼](USER_MANUAL.md)을 참고합니다.

### 1.2 로컬에서 재현

소스 코드와 전체 테스트를 직접 확인하려면 저장소를 내려받아 Java 17 환경에서 실행합니다. Gradle Wrapper와 Spring Boot 내장 Tomcat을 사용하므로 Gradle이나 별도의 WAS를 설치할 필요가 없습니다.

## 2. 시스템 구성

| 구분 | 구성 요소 |
| --- | --- |
| 애플리케이션 | Java 17, Spring Boot 3.5.16, 내장 Tomcat |
| 빌드 및 테스트 | Gradle Wrapper, JUnit 5, ArchUnit |
| 웹 화면 | Spring Boot 정적 자원으로 제공하는 HTML, CSS, JavaScript |
| 데이터 | 단일 `TaskLedger`에 저장되는 메모리 데이터 |
| 배포 환경 | Ubuntu 기반 AWS EC2, HTTP 8080 |

REST API와 정적 웹 화면은 하나의 Spring Boot 실행 JAR에 포함됩니다. 별도의 프론트엔드 서버와 데이터베이스는 사용하지 않습니다.

## 3. 로컬 설치 전 준비

### 3.1 필수 환경

- Git
- Java 17 JDK
- Chrome, Edge 등 최신 웹 브라우저
- 최초 Gradle 의존성 다운로드를 위한 인터넷 연결

Java 버전을 확인합니다.

```bash
java -version
```

출력에 Java 17이 표시되어야 합니다.

### 3.2 소스 코드 내려받기

```bash
git clone https://github.com/Nayeon07/public-facility-maintenance.git
cd public-facility-maintenance
```

## 4. 테스트 실행

### 4.1 Windows PowerShell

```powershell
.\gradlew.bat clean test
.\gradlew.bat performanceTest
```

### 4.2 Git Bash, macOS 또는 Linux

```bash
./gradlew clean test
./gradlew performanceTest
```

| 작업 | 검증 범위 |
| --- | --- |
| `test` | 단위 테스트, 유스케이스 통합 테스트, REST API 테스트, 동시성 테스트, ArchUnit 아키텍처 규칙 검사 |
| `performanceTest` | 대량 점검 등록과 유지보수 처리에 대한 순수 Java 기준 성능 검사 |

성공하면 마지막에 `BUILD SUCCESSFUL`이 표시됩니다. 실패한 경우 다음 HTML 보고서를 확인합니다.

```text
build/reports/tests/test/index.html
build/reports/tests/performanceTest/index.html
```

## 5. 로컬 실행

### 5.1 Gradle로 실행

Windows PowerShell:

```powershell
.\gradlew.bat bootRun
```

Git Bash, macOS 또는 Linux:

```bash
./gradlew bootRun
```

터미널에 Spring Boot 시작 완료 메시지가 나타나면 다음 주소에 접속합니다.

- 웹 화면: `http://localhost:8080/`
- 상태 확인: `http://localhost:8080/actuator/health`

### 5.2 실행 JAR로 실행

배포 결과물까지 확인하려면 실행 JAR를 생성합니다.

Windows PowerShell:

```powershell
.\gradlew.bat clean test bootJar
java -jar build/libs/public-facility-maintenance-1.0-SNAPSHOT.jar
```

Git Bash, macOS 또는 Linux:

```bash
./gradlew clean test bootJar
java -jar build/libs/public-facility-maintenance-1.0-SNAPSHOT.jar
```

JAR 파일에는 REST API, 정적 웹 화면, Spring Boot와 내장 Tomcat 실행에 필요한 의존성이 함께 포함됩니다.

## 6. 로컬 운영

### 6.1 상태와 로그 확인

실행 중인 터미널에서 Spring Boot 시작 로그와 오류 발생 시 출력되는 오류 로그를 확인할 수 있습니다. 기본 설정에서는 모든 HTTP 요청이 요청별로 기록되지는 않습니다. 별도 터미널에서 다음 명령으로 상태를 확인합니다.

```bash
curl http://localhost:8080/actuator/health
```

Windows에서 `curl` 사용이 어려운 경우 웹 브라우저로 상태 확인 주소를 열어도 됩니다.

### 6.2 종료와 재시작

애플리케이션을 실행한 터미널에서 `Ctrl+C`를 눌러 종료합니다. 같은 실행 명령을 다시 입력하면 애플리케이션이 재시작됩니다.

Windows PowerShell:

```powershell
.\gradlew.bat bootRun
```

Git Bash, macOS 또는 Linux:

```bash
./gradlew bootRun
```

또는 운영체제와 관계없이 생성한 JAR를 다시 실행합니다.

```bash
java -jar build/libs/public-facility-maintenance-1.0-SNAPSHOT.jar
```

### 6.3 실행 설정 변경

| 환경변수 | 기본값 | 설명 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | 로컬 HTTP 서버 포트 |
| `DEMO_DATA_ENABLED` | `true` | 시연 데이터와 시연 시나리오 생성 여부 |

Git Bash, macOS 또는 Linux 예시:

```bash
SERVER_PORT=8081 DEMO_DATA_ENABLED=true ./gradlew bootRun
```

PowerShell 예시:

```powershell
$env:SERVER_PORT = "8081"
$env:DEMO_DATA_ENABLED = "true"
.\gradlew.bat bootRun
```

포트를 변경한 경우 `http://localhost:변경한포트/`로 접속합니다.

### 6.4 시연 데이터 초기화

현재 작업 데이터는 애플리케이션 메모리에 저장됩니다. 로컬 애플리케이션을 종료하고 다시 실행하면 기존 실행 중 생성한 작업이 제거되고, `DEMO_DATA_ENABLED=true`일 때 초기 시연 데이터가 다시 구성됩니다.

## 7. 기능 확인 시나리오

### 7.1 웹 화면 전체 흐름

다음 순서로 세 유스케이스의 연결을 확인할 수 있습니다.

1. 시설 관리자 화면에서 보수가 필요한 문제를 등록합니다.
2. 배정자 화면에서 생성된 세부 작업의 위험도와 우선순위를 확인합니다.
3. 담당 부서를 선택하고 추천 후보에게 작업을 배정합니다.
4. 유지보수 담당자 화면에서 배정을 수락하고 작업을 시작합니다.
5. 실제 처리 내용을 입력하여 완료 보고합니다.
6. 시설 관리자 화면에서 완료 보고를 확인하고 PASS 또는 Non-Pass를 확정합니다.
7. 작업 기록에서 상태 변경, 담당자와 처리 내용을 확인합니다.

각 단계의 입력 항목과 반려·Non-Pass 처리 방법은 [사용자 매뉴얼](USER_MANUAL.md)에 설명되어 있습니다.

### 7.2 자동 테스트

다음 명령으로 전체 기능, 동시성 제어와 아키텍처 규칙을 함께 확인할 수 있습니다.

Windows PowerShell:

```powershell
.\gradlew.bat clean test performanceTest
```

Git Bash, macOS 또는 Linux:

```bash
./gradlew clean test performanceTest
```

### 7.3 REST API 확인

엔드포인트별 요청값, 전체 정상 흐름, 반려와 Non-Pass 요청 예시는 [API 테스트 가이드](API_TEST_GUIDE.md)를 참고합니다. 가이드의 `BASE_URL`을 공개 서버 또는 로컬 주소로 설정할 수 있습니다.

```bash
# 공개 배포 서버
export BASE_URL="http://52.78.64.146:8080"

# 로컬 실행 환경
# export BASE_URL="http://localhost:8080"
```

## 8. 공개 배포 구성 및 운영

최종 애플리케이션은 Java 17이 설치된 Ubuntu 기반 AWS EC2에서 Spring Boot 실행 JAR로 동작합니다. 내장 Tomcat이 8080 포트에서 웹 화면과 REST API를 함께 제공합니다.

![최종 시스템 배포 구성](images/deployment-diagram.png)

공개 서버 이용자는 HTTP 주소를 통해 웹 화면, REST API와 헬스체크에 접근할 수 있으며 AWS 콘솔, SSH 키 또는 서버 계정은 필요하지 않습니다. 다음 운영 절차는 서버 관리 권한과 EC2 접속용 키를 가진 운영자가 새 버전을 배포하거나 애플리케이션을 재시작할 때 사용합니다.

### 8.1 JAR 빌드와 업로드

먼저 로컬에서 테스트를 통과한 실행 JAR를 생성합니다.

Windows PowerShell:

```powershell
.\gradlew.bat clean test bootJar
$KEY_PATH = "C:\path\team03.pem"
$EC2_IP = "52.78.64.146"
ssh -i $KEY_PATH "ubuntu@$EC2_IP" "mkdir -p /home/ubuntu/app"
scp -i $KEY_PATH build/libs/public-facility-maintenance-1.0-SNAPSHOT.jar "ubuntu@${EC2_IP}:/home/ubuntu/app/app.jar"
```

Git Bash, macOS 또는 Linux:

```bash
./gradlew clean test bootJar
export KEY_PATH="/path/to/team03.pem"
export EC2_IP="52.78.64.146"
ssh -i "$KEY_PATH" ubuntu@"$EC2_IP" "mkdir -p /home/ubuntu/app"
scp -i "$KEY_PATH" build/libs/public-facility-maintenance-1.0-SNAPSHOT.jar \
  ubuntu@"$EC2_IP":/home/ubuntu/app/app.jar
```

빌드 결과물은 업로드 과정에서 서버의 실행 파일명인 `app.jar`로 변경합니다.

### 8.2 실행과 상태 확인

EC2에 SSH로 접속한 뒤 애플리케이션을 백그라운드로 실행합니다.

```bash
ssh -i "$KEY_PATH" ubuntu@"$EC2_IP"
cd /home/ubuntu/app
nohup java -jar app.jar > app.log 2>&1 < /dev/null &
echo $! > app.pid
exit
```

Git Bash, macOS 또는 Linux에서는 다음 명령으로 상태를 확인합니다.

```bash
curl --max-time 5 "http://$EC2_IP:8080/actuator/health"
```

Windows PowerShell에서는 다음과 같이 확인합니다.

```powershell
Invoke-RestMethod "http://${EC2_IP}:8080/actuator/health"
```

응답의 `status`가 `UP`이면 정상적으로 실행된 것입니다.

### 8.3 로그 확인, 종료와 재시작

EC2에 접속한 뒤 최근 로그 또는 실시간 로그를 확인합니다.

```bash
cd /home/ubuntu/app
tail -n 100 app.log
tail -f app.log
```

애플리케이션을 종료할 때는 저장된 프로세스 ID를 사용합니다.

```bash
cd /home/ubuntu/app
kill "$(cat app.pid)"
```

종료 후 새 JAR를 업로드했다면 다음 명령으로 다시 실행합니다.

```bash
cd /home/ubuntu/app
nohup java -jar app.jar > app.log 2>&1 < /dev/null &
echo $! > app.pid
```

재시작하면 메모리에 저장된 기존 작업이 제거되고, `DEMO_DATA_ENABLED=true`일 때 시연 데이터가 다시 구성됩니다. 배치 구조와 계층별 구성은 최종보고서의 Deployment Diagram에서 확인할 수 있습니다.

## 9. 주요 산출물 위치

| 산출물 | 위치 |
| --- | --- |
| Java 소스 코드 | `src/main/java` |
| 정적 웹 화면 | `src/main/resources/static` |
| 단위·통합·동시성 테스트 | `src/test/java` |
| 성능 테스트 | `src/performanceTest/java` |
| 실행 설정 | `src/main/resources/application.yml` |
| 실행 JAR | `build/libs/public-facility-maintenance-1.0-SNAPSHOT.jar` |
| 사용자·설치·API 문서 | `docs` |

## 10. 문제 해결

| 증상 | 확인 및 조치 |
| --- | --- |
| `Could not find or load main class` | IDE 실행 설정 대신 Gradle의 `bootRun` 또는 생성한 실행 JAR를 사용합니다. |
| `Address already in use` | 기존 8080 포트 프로세스를 종료하거나 `SERVER_PORT`를 다른 값으로 설정합니다. |
| Gradle 의존성 다운로드 실패 | 인터넷 연결과 프록시 설정을 확인한 뒤 다시 실행합니다. |
| 테스트 실패 | `build/reports/tests` 아래의 해당 HTML 보고서에서 실패한 테스트와 메시지를 확인합니다. |
| 공개 서버에 접속할 수 없음 | 로컬 설치 절차로 시스템을 실행하여 동일한 기능을 확인합니다. |
| 웹 화면의 목록이 갱신되지 않음 | 화면의 새로고침 버튼 또는 `전체 현황 새로고침`을 누릅니다. |
| 로컬 실행 후 시연 데이터가 없음 | `DEMO_DATA_ENABLED`가 `true`인지 확인하고 애플리케이션을 재시작합니다. |

## 11. 실행 환경 참고 사항

- 로그인 기능이 없는 시연용 시스템이므로 왼쪽 메뉴에서 시설 관리자, 배정자, 유지보수 담당자 역할을 직접 선택합니다.
- 공개 서버에서 생성한 데이터는 다른 사용자 요청과 함께 메모리에 유지될 수 있습니다.
- 독립된 초기 상태에서 반복 실행하려면 로컬에서 실행하거나 자동 테스트를 사용합니다.
- 실제 시스템 상태를 확인하는 기준은 `/actuator/health`, 웹 화면과 자동 테스트 결과입니다.
