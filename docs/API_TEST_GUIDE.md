# API 테스트 가이드

팀원이 로컬 또는 EC2 서버에서 공공시설 점검부터 유지보수 결과 검토까지의 흐름을 확인하기 위한 문서입니다.

## 1. 테스트 준비

서버를 실행한 뒤 테스트할 주소를 지정합니다. 현재 배포된 EC2 API 주소는 `http://52.78.64.146:8080`입니다.

```bash
# EC2 서버
export BASE_URL="http://52.78.64.146:8080"

# 로컬 서버를 테스트하는 경우 위 줄 대신 사용
# export BASE_URL="http://localhost:8080"

curl "$BASE_URL/actuator/health"
```

정상 응답은 다음과 같습니다.

```json
{"status":"UP"}
```

데이터는 메모리에 저장되므로 서버를 재시작하면 아래 초기 데이터로 돌아갑니다. 점검 결과 ID인 `resultId`는 중복되지 않게 사용해야 합니다.

## 2. 시연용 초기 데이터

### 시설

| 시설 ID | 시설명 | 설치일 | 유지보수 누적 횟수 |
| --- | --- | --- | ---: |
| `F-001` | 중앙공원 놀이터 | 2016-01-01 | 2 |
| `F-002` | 시청 앞 가로등 | 2021-03-15 | 0 |

### 부서와 유지보수 담당자

| 부서 | 담당자 ID | 담당자명 | 정기 휴무일 |
| --- | --- | --- | --- |
| `D-001` 전기팀 | `W-001` | 전기 담당자 1 | 일요일 |
| `D-001` 전기팀 | `W-002` | 전기 담당자 2 | 토요일 |
| `D-002` 기구팀 | `W-003` | 기구 담당자 1 | 월요일 |
| `D-002` 기구팀 | `W-004` | 기구 담당자 2 | 화요일 |

### 요청에 사용하는 값

| 구분 | 사용 가능한 값 |
| --- | --- |
| 손상 정도 `severity` | `MINOR`, `MODERATE`, `SEVERE` |
| 검토 판정 `decision` | `PASS`, `NON_PASS` |
| 반려 유형 `type` | `PERSONAL_SCHEDULE`, `DEPARTMENT_MISMATCH` |
| 작업 상태 `state` | `CREATED`, `WAITING_ASSIGNMENT`, `ASSIGNED`, `IN_PROGRESS`, `PENDING_REVIEW`, `COMPLETED` |

## 3. API 목록

### 공통

| Method | URL | 기능 | 정상 상태 코드 |
| --- | --- | --- | ---: |
| GET | `/actuator/health` | 서버 상태 확인 | 200 |

### UC03 시설 점검 등록 및 결과 검토

| Method | URL | 기능 | 주요 요청값 | 정상 상태 코드 |
| --- | --- | --- | --- | ---: |
| POST | `/api/inspections/normal` | 정상 점검 결과 등록 | `facilityId`, `resultId` | 201 |
| POST | `/api/inspections/issues` | 문제 신고 및 작업 생성 | `facilityId`, `resultId`, `items[]` | 201 |
| GET | `/api/inspections/reviews` | 검토 대기 작업 목록 조회 | 없음 | 200 |
| GET | `/api/inspections/reviews/{taskId}` | 완료 보고 및 세부 작업 조회 | 경로의 `taskId` | 200 |
| POST | `/api/inspections/reviews/{taskId}` | PASS/Non-Pass 결과 확정 | `judgments[]` | 200 |

### UC04 위험도 평가 및 배정

| Method | URL | 기능 | 주요 요청값 | 정상 상태 코드 |
| --- | --- | --- | --- | ---: |
| GET | `/api/assignments/pending-items` | 배정 대기 세부 작업 조회 | 없음 | 200 |
| GET | `/api/assignments/items/{workItemId}` | 세부 작업과 위험도 조회 | 경로의 `workItemId` | 200 |
| GET | `/api/assignments/departments` | 부서 목록 조회 | 없음 | 200 |
| POST | `/api/assignments/items/{workItemId}/department` | 부서 지정 및 후보 추천 | `departmentId` | 200 |
| POST | `/api/assignments/items/{workItemId}/assignee` | 담당자 배정 | `workerId` | 200 |

### UC05 유지보수 처리

| Method | URL | 기능 | 주요 요청값 | 정상 상태 코드 |
| --- | --- | --- | --- | ---: |
| GET | `/api/maintenance/workers/{workerId}/items` | 담당자에게 활성 배정된 작업 조회 | 경로의 `workerId` | 200 |
| POST | `/api/maintenance/assignments/{assignmentId}/accept` | 배정 수락 | `workerId` | 200 |
| POST | `/api/maintenance/items/{workItemId}/start` | 작업 시작 | `workerId` | 200 |
| POST | `/api/maintenance/items/{workItemId}/report` | 처리 내용 및 완료 보고 | `workerId`, `content` | 200 |
| POST | `/api/maintenance/assignments/{assignmentId}/reject` | 배정 반려 | `workerId`, `type`, `reason` | 200 |

## 4. 전체 정상 흐름 테스트

아래 명령은 하나의 문제를 신고하고, 추천 담당자를 배정하여 완료 보고한 뒤 PASS로 검토합니다. Git Bash에서 순서대로 실행할 수 있습니다.

### 4.1 문제 신고와 작업 생성

```bash
RESULT_ID="R-TEAM-$(date +%s)"

ISSUE_RESPONSE=$(curl -sS -X POST "$BASE_URL/api/inspections/issues" \
  -H "Content-Type: application/json" \
  -d "{
    \"facilityId\": \"F-001\",
    \"resultId\": \"$RESULT_ID\",
    \"items\": [
      {
        \"part\": \"그네 연결부\",
        \"observation\": \"고정 볼트가 풀려 흔들림\",
        \"severity\": \"MODERATE\",
        \"repairNeeded\": \"볼트 조임 및 손상 부품 교체\"
      }
    ]
  }")

echo "$ISSUE_RESPONSE"
TASK_ID=$(echo "$ISSUE_RESPONSE" | grep -o '"taskId":"[^"]*"' | head -1 | cut -d'"' -f4)
```

응답의 `taskId`가 생성되면 정상입니다.

### 4.2 위험도 확인과 부서 지정

```bash
PENDING_RESPONSE=$(curl -sS "$BASE_URL/api/assignments/pending-items")
echo "$PENDING_RESPONSE"

ITEM_ID="${TASK_ID}-1"

curl -sS "$BASE_URL/api/assignments/items/$ITEM_ID"
curl -sS "$BASE_URL/api/assignments/departments"

CANDIDATES=$(curl -sS -X POST \
  "$BASE_URL/api/assignments/items/$ITEM_ID/department" \
  -H "Content-Type: application/json" \
  -d '{"departmentId":"D-002"}')

echo "$CANDIDATES"
WORKER_ID=$(echo "$CANDIDATES" | grep -o '"workerId":"[^"]*"' | head -1 | cut -d'"' -f4)
```

후보는 휴무일, 당일 개인 일정 반려, 활성 작업 수와 부서를 반영합니다. 실행하는 요일에 따라 추천되는 담당자가 달라질 수 있으므로 첫 번째 후보 ID를 사용합니다.

### 4.3 담당자 배정

```bash
curl -sS -X POST "$BASE_URL/api/assignments/items/$ITEM_ID/assignee" \
  -H "Content-Type: application/json" \
  -d "{\"workerId\":\"$WORKER_ID\"}"

WORKER_ITEMS=$(curl -sS "$BASE_URL/api/maintenance/workers/$WORKER_ID/items")
echo "$WORKER_ITEMS"

ASSIGNMENT_ID=$(echo "$WORKER_ITEMS" | grep -o '"assignmentId":"[^"]*"' | head -1 | cut -d'"' -f4)
```

배정 응답의 `assigned`가 `true`이고 상태가 `ASSIGNED`이면 정상입니다.

### 4.4 배정 수락, 작업 시작, 완료 보고

```bash
curl -sS -X POST \
  "$BASE_URL/api/maintenance/assignments/$ASSIGNMENT_ID/accept" \
  -H "Content-Type: application/json" \
  -d "{\"workerId\":\"$WORKER_ID\"}"

curl -sS -X POST "$BASE_URL/api/maintenance/items/$ITEM_ID/start" \
  -H "Content-Type: application/json" \
  -d "{\"workerId\":\"$WORKER_ID\"}"

curl -sS -X POST "$BASE_URL/api/maintenance/items/$ITEM_ID/report" \
  -H "Content-Type: application/json" \
  -d "{
    \"workerId\": \"$WORKER_ID\",
    \"content\": \"연결부 볼트 교체 및 조임 완료\"
  }"
```

각 응답의 상태는 수락 후 `ASSIGNED`, 시작 후 `IN_PROGRESS`, 완료 보고 후 `PENDING_REVIEW` 순서입니다.

### 4.5 완료 결과 조회와 PASS 판정

```bash
curl -sS "$BASE_URL/api/inspections/reviews"
curl -sS "$BASE_URL/api/inspections/reviews/$TASK_ID"

curl -sS -X POST "$BASE_URL/api/inspections/reviews/$TASK_ID" \
  -H "Content-Type: application/json" \
  -d '{
    "judgments": [
      {
        "itemNo": 1,
        "decision": "PASS",
        "followUp": null
      }
    ]
  }'

curl -sS "$BASE_URL/api/inspections/reviews"
```

PASS 응답에는 `reviewId`가 생성되고 `followUpTaskId`는 `null`입니다. 해당 작업은 검토 대기 목록에서 사라지고 최종 상태가 `COMPLETED`가 됩니다.

## 5. 개별 요청 예시

### 정상 점검 결과 등록

정상 결과는 유지보수 작업을 만들지 않습니다.

```bash
curl -sS -X POST "$BASE_URL/api/inspections/normal" \
  -H "Content-Type: application/json" \
  -d "{
    \"facilityId\": \"F-002\",
    \"resultId\": \"R-NORMAL-$(date +%s)\"
  }"
```

### Non-Pass 판정

아래 요청은 이미 `PENDING_REVIEW` 상태인 작업에 사용합니다. Non-Pass 항목을 바탕으로 새로운 후속 작업이 생성됩니다.

```bash
curl -sS -X POST "$BASE_URL/api/inspections/reviews/$TASK_ID" \
  -H "Content-Type: application/json" \
  -d '{
    "judgments": [
      {
        "itemNo": 1,
        "decision": "NON_PASS",
        "followUp": {
          "observation": "교체 후에도 연결부가 흔들림",
          "severity": "MODERATE",
          "repairNeeded": "연결부 전체 재조립"
        }
      }
    ]
  }'
```

응답의 `followUpTaskId`에는 새 작업 ID가 들어갑니다. 새 작업은 다시 위험도 평가와 배정 흐름을 거칩니다.

### 배정 반려

아래 요청은 활성 배정에 사용합니다.

```bash
curl -sS -X POST \
  "$BASE_URL/api/maintenance/assignments/$ASSIGNMENT_ID/reject" \
  -H "Content-Type: application/json" \
  -d "{
    \"workerId\": \"$WORKER_ID\",
    \"type\": \"PERSONAL_SCHEDULE\",
    \"reason\": \"당일 개인 일정\"
  }"
```

- `PERSONAL_SCHEDULE`: 해당 담당자는 당일 후보에서 제외되고 세부 작업은 `WAITING_ASSIGNMENT`로 돌아갑니다.
- `DEPARTMENT_MISMATCH`: 기존 부서 연결을 해제하고 세부 작업은 `WAITING_ASSIGNMENT`로 돌아갑니다. 배정자가 부서를 다시 지정해야 합니다.

## 6. 응답에서 확인할 주요 필드

| 응답 | 주요 필드 |
| --- | --- |
| 문제 신고 | `resultId`, `taskId` |
| 배정 대기 세부 작업 | `workItemId`, 문제 내용, `state`, `riskScore`, `priorityGrade`, `departmentName` |
| 후보 추천 | `workerId`, `regularDayOff`, `workload` |
| 담당자 작업 | `assignmentId`, `workItemId`, `state`, 배정·수락·시작 시각 |
| 완료 결과 상세 | 처리 내용, 시작·보고 시각, 항목별 판정 |
| 검토 확정 | `reviewId`, `followUpTaskId` |

## 7. 오류 응답

| 상태 코드 | 의미 |
| ---: | --- |
| 400 | 필수값 누락, 잘못된 ID나 JSON, 허용되지 않은 요청값 |
| 403 | 해당 작업에 배정되지 않은 담당자의 수락·시작·보고·반려 |
| 409 | 현재 작업 상태에서 허용되지 않는 동작 또는 중복 처리 |

오류 응답은 다음 형식입니다.

```json
{
  "timestamp": "2026-12-08T00:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "요청값을 확인해 주세요",
  "path": "/api/inspections/issues",
  "violations": {
    "facilityId": "시설 ID는 필수입니다"
  }
}
```

