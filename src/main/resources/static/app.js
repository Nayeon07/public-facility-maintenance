const STORAGE_KEY = "pfm-demo-context";

const state = {
    taskId: null,
    workItemId: null,
    workerId: null,
    assignmentId: null,
    reviewTaskId: null,
    selectedPendingItem: null,
    departments: [],
};

const labels = {
    severity: {
        MINOR: "경미",
        MODERATE: "보통",
        SEVERE: "심각",
    },
    taskState: {
        CREATED: "작업 생성",
        WAITING_ASSIGNMENT: "배정 대기",
        ASSIGNED: "배정 완료",
        IN_PROGRESS: "처리 중",
        PENDING_REVIEW: "검토 대기",
        COMPLETED: "완료",
    },
    day: {
        MONDAY: "월요일",
        TUESDAY: "화요일",
        WEDNESDAY: "수요일",
        THURSDAY: "목요일",
        FRIDAY: "금요일",
        SATURDAY: "토요일",
        SUNDAY: "일요일",
    },
    rejectType: {
        PERSONAL_SCHEDULE: "개인 일정",
        DEPARTMENT_MISMATCH: "부서 불일치",
    },
};

const viewTitles = {
    "facility-manager": "시설 관리자 화면",
    assignment: "배정자 화면",
    maintenance: "유지보수 담당자 화면",
};

document.addEventListener("DOMContentLoaded", () => {
    restoreContext();
    bindNavigation();
    bindForms();

    if (state.workerId) {
        document.querySelector("#worker-select").value = state.workerId;
    }

    loadDepartments();
    loadPendingItems();
    loadReviews();
    loadManagerRecords();
    loadAssignmentRecords();
    if (state.workerId) {
        loadWorkerItems();
        loadWorkerRecords();
    }
});

function bindNavigation() {
    document.querySelectorAll("[data-view]").forEach((button) => {
        button.addEventListener("click", () => switchView(button.dataset.view));
    });

    document.querySelector("#refresh-all").addEventListener("click", refreshAll);
    document.querySelector("#load-pending").addEventListener("click", loadPendingItems);
    document.querySelector("#recommend-candidates").addEventListener("click", recommendCandidates);
    document.querySelector("#load-worker-items").addEventListener("click", loadWorkerItems);
    document.querySelector("#load-reviews").addEventListener("click", loadReviews);
    document.querySelector("#load-manager-records").addEventListener("click", loadManagerRecords);
    document.querySelector("#load-assignment-records").addEventListener("click", loadAssignmentRecords);
    document.querySelector("#load-worker-records").addEventListener("click", loadWorkerRecords);
}

function bindForms() {
    document.querySelector("#issue-form").addEventListener("submit", registerIssue);
    document.querySelector("#normal-form").addEventListener("submit", recordNormal);
    document.querySelector("#review-form").addEventListener("submit", submitReview);
    document.querySelector("#worker-select").addEventListener("change", (event) => {
        state.workerId = event.target.value;
        state.assignmentId = null;
        saveContext();
        loadWorkerItems();
        loadWorkerRecords();
    });
}

function switchView(view) {
    document.querySelectorAll("[data-view]").forEach((button) => {
        button.classList.toggle("active", button.dataset.view === view);
    });
    document.querySelectorAll("[data-panel]").forEach((panel) => {
        panel.classList.toggle("active", panel.dataset.panel === view);
    });
    document.querySelector("#active-view-title").textContent = viewTitles[view] || "유지보수 업무 대시보드";
    window.scrollTo({ top: 0, behavior: "smooth" });
}

async function api(path, options = {}) {
    const requestOptions = { ...options };
    if (requestOptions.body) {
        requestOptions.headers = {
            "Content-Type": "application/json",
            ...(requestOptions.headers || {}),
        };
    }

    const response = await fetch(path, requestOptions);
    const text = await response.text();
    let body = null;
    if (text) {
        try {
            body = JSON.parse(text);
        } catch {
            body = text;
        }
    }

    if (!response.ok) {
        const isApplicationError = body
            && typeof body === "object"
            && Object.prototype.hasOwnProperty.call(body, "violations");
        const message = isApplicationError && body.message
            ? body.message
            : "요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.";
        const details = isApplicationError && body.violations
            ? Object.values(body.violations).join(", ")
            : "";
        const error = new Error(details ? `${message}: ${details}` : message);
        error.isUserMessage = true;
        throw error;
    }
    return body;
}

async function refreshAll(event) {
    const button = event?.currentTarget;
    await withBusy(button, "새로고침 중", async () => {
        const jobs = [
            loadPendingItems(), loadReviews(),
            loadManagerRecords(), loadAssignmentRecords(),
        ];
        if (state.workerId) jobs.push(loadWorkerItems(), loadWorkerRecords());
        await Promise.allSettled(jobs);
        showToast("전체 현황을 새로고침했습니다.");
    });
}

async function registerIssue(event) {
    event.preventDefault();
    const button = event.submitter;
    const payload = {
        facilityId: valueOf("#issue-facility"),
        resultId: makeResultId("WEB"),
        items: [{
            part: valueOf("#issue-part"),
            observation: valueOf("#issue-observation"),
            severity: valueOf("#issue-severity"),
            repairNeeded: valueOf("#issue-repair"),
        }],
    };

    await withBusy(button, "생성 중", async () => {
        try {
            const result = await api("/api/inspections/issues", {
                method: "POST",
                body: JSON.stringify(payload),
            });
            state.taskId = result.taskId;
            state.workItemId = `${result.taskId}-1`;
            state.selectedPendingItem = null;
            saveContext();

            const resultBox = document.querySelector("#issue-result");
            resultBox.innerHTML = `
                <strong>유지보수 작업을 생성했습니다.</strong>
                작업 ID: ${escapeHtml(displayId(result.taskId))} · 점검 결과 ID: ${escapeHtml(result.resultId)}
                <button class="text-button" type="button" data-next-assignment>배정 단계로 이동</button>
            `;
            resultBox.classList.remove("hidden");
            resultBox.querySelector("[data-next-assignment]").addEventListener("click", () => {
                switchView("assignment");
                loadPendingItems();
            });
            showToast("문제 신고와 위험도 평가가 완료되었습니다.");
            await Promise.all([
                loadPendingItems(), loadManagerRecords(), loadAssignmentRecords(),
                refreshMetricCounts(),
            ]);
        } catch (error) {
            showError(error);
        }
    });
}

async function recordNormal(event) {
    event.preventDefault();
    const button = event.submitter;
    const payload = {
        facilityId: valueOf("#normal-facility"),
        resultId: makeResultId("NORMAL"),
    };

    await withBusy(button, "저장 중", async () => {
        try {
            const result = await api("/api/inspections/normal", {
                method: "POST",
                body: JSON.stringify(payload),
            });
            showToast(`정상 점검 결과 ${result.resultId}을 저장했습니다.`);
        } catch (error) {
            showError(error);
        }
    });
}

async function loadPendingItems(event) {
    const button = event?.currentTarget;
    await withBusy(button, "조회 중", async () => {
        try {
            const items = await api("/api/assignments/pending-items");
            document.querySelector("#pending-count").textContent = items.length;
            renderPendingItems(items);

            if (state.workItemId) {
                const current = items.find((item) => item.workItemId === state.workItemId);
                if (current) {
                    selectPendingItem(current, false);
                } else {
                    clearPendingItemView();
                }
            }
            if (!items.length) clearPendingItemView();
        } catch (error) {
            document.querySelector("#pending-list").innerHTML = emptyMessage("배정 대기 목록을 불러오지 못했습니다.");
            showError(error);
        }
    });
}

function renderPendingItems(items) {
    const container = document.querySelector("#pending-list");
    if (!items.length) {
        container.className = "item-list empty-state";
        container.textContent = "현재 배정 대기 중인 세부 작업이 없습니다.";
        return;
    }

    container.className = "item-list";
    container.innerHTML = items.map((item) => `
        <button class="list-entry ${item.workItemId === state.workItemId ? "selected" : ""}"
                type="button" data-work-item-id="${escapeHtml(item.workItemId)}">
            <div class="entry-top">
                <strong>${escapeHtml(item.part)}</strong>
                <span class="priority-badge">P${item.priorityGrade}</span>
            </div>
            <p class="entry-subtitle">${escapeHtml(item.observation)}</p>
            <div class="entry-meta">
                <span>위험도 ${item.riskScore}</span>
                <span>${escapeHtml(labels.severity[item.severity] || item.severity)}</span>
                <span>${escapeHtml(item.departmentName || "부서 미지정")}</span>
            </div>
        </button>
    `).join("");

    container.querySelectorAll("[data-work-item-id]").forEach((entry) => {
        entry.addEventListener("click", () => {
            const item = items.find((candidate) => candidate.workItemId === entry.dataset.workItemId);
            selectPendingItem(item);
            container.querySelectorAll(".list-entry").forEach((node) => node.classList.remove("selected"));
            entry.classList.add("selected");
        });
    });
}

function selectPendingItem(item, clearCandidates = true) {
    state.selectedPendingItem = item;
    state.workItemId = item.workItemId;
    state.taskId = item.workItemId.substring(0, item.workItemId.lastIndexOf("-"));
    saveContext();

    document.querySelector("#assignment-detail").className = "detail-summary";
    document.querySelector("#assignment-detail").innerHTML = `
        ${detailRow("세부 작업 ID", displayId(item.workItemId))}
        ${detailRow("발견 부분", item.part)}
        ${detailRow("관찰한 문제", item.observation)}
        ${detailRow("보수 필요 내용", item.repairNeeded)}
        ${detailRow("손상 정도", labels.severity[item.severity] || item.severity)}
        ${detailRow("위험도", `${item.riskScore}점 · 우선순위 ${item.priorityGrade}등급`)}
        ${detailRow("현재 부서", item.departmentName || "미지정")}
        ${item.lastRejectType === "DEPARTMENT_MISMATCH"
            ? detailRow("최근 반려 부서", item.lastRejectedDepartmentName || "확인 불가")
            : ""}
        ${item.lastRejectType ? detailRow("최근 반려 유형", labels.rejectType[item.lastRejectType] || item.lastRejectType) : ""}
        ${item.lastRejectReason ? detailRow("최근 반려 사유", item.lastRejectReason) : ""}
    `;
    document.querySelector("#department-actions").classList.remove("hidden");
    if (clearCandidates) document.querySelector("#candidate-list").innerHTML = "";

    if (item.departmentName && state.departments.length) {
        const department = state.departments.find((candidate) => candidate.name === item.departmentName);
        if (department) document.querySelector("#department-select").value = department.departmentId;
    }
}

function clearPendingItemView() {
    state.selectedPendingItem = null;
    const detail = document.querySelector("#assignment-detail");
    detail.className = "empty-state bordered";
    detail.textContent = "선택된 세부 작업이 없습니다.";
    document.querySelector("#department-actions").classList.add("hidden");
    document.querySelector("#candidate-list").innerHTML = "";
}

async function loadDepartments() {
    try {
        state.departments = await api("/api/assignments/departments");
        const select = document.querySelector("#department-select");
        select.innerHTML = state.departments.map((department) => `
            <option value="${escapeHtml(department.departmentId)}">
                ${escapeHtml(department.departmentId)} · ${escapeHtml(department.name)}
            </option>
        `).join("");
    } catch (error) {
        showError(error);
    }
}

async function recommendCandidates(event) {
    if (!state.workItemId) {
        showToast("먼저 배정할 세부 작업을 선택해 주세요.", true);
        return;
    }
    const departmentId = valueOf("#department-select");
    await withBusy(event.currentTarget, "추천 중", async () => {
        try {
            const candidates = await api(`/api/assignments/items/${encodeURIComponent(state.workItemId)}/department`, {
                method: "POST",
                body: JSON.stringify({ departmentId }),
            });
            const department = state.departments.find((item) => item.departmentId === departmentId);
            if (state.selectedPendingItem && department) {
                state.selectedPendingItem = {
                    ...state.selectedPendingItem,
                    departmentName: department.name,
                };
                selectPendingItem(state.selectedPendingItem, false);
            }
            renderCandidates(candidates);
            if (!candidates.length) {
                showToast("현재 조건에 맞는 담당자가 없습니다.", true);
            }
        } catch (error) {
            showError(error);
        }
    });
}

function renderCandidates(candidates) {
    const container = document.querySelector("#candidate-list");
    if (!candidates.length) {
        container.innerHTML = emptyMessage("현재 배정 가능한 후보가 없습니다.");
        return;
    }
    container.innerHTML = candidates.map((candidate, index) => `
        <div class="candidate-entry">
            <div>
                <strong>${index === 0 ? "추천 · " : ""}${escapeHtml(candidate.name)}</strong>
                <small>${escapeHtml(candidate.workerId)} · 업무량 ${candidate.workload}건 · 휴무 ${escapeHtml(labels.day[candidate.regularDayOff] || candidate.regularDayOff)}</small>
            </div>
            <button class="primary-button" type="button" data-assign-worker="${escapeHtml(candidate.workerId)}">배정</button>
        </div>
    `).join("");

    container.querySelectorAll("[data-assign-worker]").forEach((button) => {
        button.addEventListener("click", () => assignWorker(button.dataset.assignWorker, button));
    });
}

async function assignWorker(workerId, button) {
    await withBusy(button, "배정 중", async () => {
        try {
            const result = await api(`/api/assignments/items/${encodeURIComponent(state.workItemId)}/assignee`, {
                method: "POST",
                body: JSON.stringify({ workerId }),
            });
            if (!result.assigned) {
                showToast("후보 조건이 변경되어 배정하지 못했습니다. 후보를 다시 조회해 주세요.", true);
                return;
            }
            state.workerId = workerId;
            state.assignmentId = null;
            document.querySelector("#worker-select").value = workerId;
            saveContext();
            showToast(`${workerId} 담당자에게 작업을 배정했습니다.`);
            await Promise.all([
                loadPendingItems(), loadWorkerItems(), loadManagerRecords(),
                loadAssignmentRecords(), loadWorkerRecords(), refreshMetricCounts(),
            ]);
            switchView("maintenance");
        } catch (error) {
            showError(error);
        }
    });
}

async function loadWorkerItems(event) {
    const button = event?.currentTarget;
    const workerId = valueOf("#worker-select");
    state.workerId = workerId;
    saveContext();

    await withBusy(button, "조회 중", async () => {
        try {
            const items = await api(`/api/maintenance/workers/${encodeURIComponent(workerId)}/items`);
            document.querySelector("#active-count").textContent = items.length;
            renderWorkerItems(items, workerId);
            const current = items.find((item) => item.workItemId === state.workItemId) || items[0];
            if (current) {
                state.assignmentId = current.assignmentId;
                state.workItemId = current.workItemId;
                saveContext();
            }
        } catch (error) {
            document.querySelector("#worker-items").innerHTML = emptyMessage("담당 작업을 불러오지 못했습니다.");
            showError(error);
        }
    });
}

function renderWorkerItems(items, workerId) {
    const container = document.querySelector("#worker-items");
    if (!items.length) {
        container.className = "work-card-list empty-state";
        container.textContent = "현재 담당자에게 활성 배정된 작업이 없습니다.";
        return;
    }
    container.className = "work-card-list";
    container.innerHTML = items.map((item) => {
        const canAccept = item.state === "ASSIGNED" && !item.acceptedAt;
        const canStart = item.state === "ASSIGNED" && Boolean(item.acceptedAt);
        const canReport = item.state === "IN_PROGRESS";
        const canReject = item.state === "ASSIGNED" || item.state === "IN_PROGRESS";
        return `
            <article class="work-entry" data-work-entry="${escapeHtml(item.workItemId)}">
                <div class="work-top">
                    <strong>${escapeHtml(item.part)}</strong>
                    <span class="state-badge ${stateClass(item.state)}">${escapeHtml(labels.taskState[item.state] || item.state)}</span>
                </div>
                <p>${escapeHtml(item.observation)}</p>
                <div class="work-meta">
                    <div><span>담당 부서</span><strong>${escapeHtml(item.departmentName || "미지정")}</strong></div>
                    <div><span>손상 정도</span><strong>${escapeHtml(labels.severity[item.severity] || item.severity)}</strong></div>
                    <div><span>배정 시각</span><strong>${formatDate(item.assignedAt)}</strong></div>
                    <div><span>수락 시각</span><strong>${formatDate(item.acceptedAt)}</strong></div>
                </div>
                <div class="work-actions">
                    ${canAccept ? `<button class="primary-button" type="button" data-action="accept">배정 수락</button>` : ""}
                    ${canStart ? `<button class="primary-button" type="button" data-action="start">작업 시작</button>` : ""}
                </div>
                ${canReport ? `
                    <form class="report-form" data-report-form>
                        <input name="content" type="text" placeholder="실제 처리한 내용을 입력하세요" required>
                        <button class="primary-button" type="submit">완료 보고</button>
                    </form>
                ` : ""}
                ${canReject ? `
                    <form class="reject-form" data-reject-form>
                        <select name="type" aria-label="반려 유형">
                            <option value="PERSONAL_SCHEDULE">개인 일정</option>
                            <option value="DEPARTMENT_MISMATCH">부서 불일치</option>
                        </select>
                        <input name="reason" type="text" placeholder="반려 사유" required>
                        <button class="danger-button" type="submit">반려</button>
                    </form>
                ` : ""}
            </article>
        `;
    }).join("");

    items.forEach((item) => {
        const entry = container.querySelector(`[data-work-entry="${cssEscape(item.workItemId)}"]`);
        entry.querySelectorAll("[data-action]").forEach((button) => {
            button.addEventListener("click", () => handleMaintenanceAction(button.dataset.action, item, workerId, button));
        });
        entry.querySelector("[data-report-form]")?.addEventListener("submit", (event) => {
            event.preventDefault();
            submitWorkReport(item, workerId, event.currentTarget, event.submitter);
        });
        entry.querySelector("[data-reject-form]")?.addEventListener("submit", (event) => {
            event.preventDefault();
            rejectAssignment(item, workerId, event.currentTarget, event.submitter);
        });
    });
}

async function handleMaintenanceAction(action, item, workerId, button) {
    const endpoint = action === "accept"
        ? `/api/maintenance/assignments/${encodeURIComponent(item.assignmentId)}/accept`
        : `/api/maintenance/items/${encodeURIComponent(item.workItemId)}/start`;
    const label = action === "accept" ? "수락 중" : "시작 중";

    await withBusy(button, label, async () => {
        try {
            await api(endpoint, {
                method: "POST",
                body: JSON.stringify({ workerId }),
            });
            showToast(action === "accept" ? "배정을 수락했습니다." : "작업을 시작했습니다.");
            await loadWorkerItems();
        } catch (error) {
            showError(error);
        }
    });
}

async function submitWorkReport(item, workerId, form, button) {
    const content = new FormData(form).get("content");
    await withBusy(button, "보고 중", async () => {
        try {
            await api(`/api/maintenance/items/${encodeURIComponent(item.workItemId)}/report`, {
                method: "POST",
                body: JSON.stringify({ workerId, content }),
            });
            showToast("처리 결과를 보고했습니다. 시설 관리자의 검토를 기다립니다.");
            await Promise.all([
                loadWorkerItems(), loadReviews(), loadManagerRecords(),
                loadAssignmentRecords(), loadWorkerRecords(), refreshMetricCounts(),
            ]);
            switchView("facility-manager");
        } catch (error) {
            showError(error);
        }
    });
}

async function rejectAssignment(item, workerId, form, button) {
    const formData = new FormData(form);
    await withBusy(button, "반려 중", async () => {
        try {
            await api(`/api/maintenance/assignments/${encodeURIComponent(item.assignmentId)}/reject`, {
                method: "POST",
                body: JSON.stringify({
                    workerId,
                    type: formData.get("type"),
                    reason: formData.get("reason"),
                }),
            });
            showToast("배정을 반려했습니다. 작업이 배정 대기로 돌아갑니다.");
            state.assignmentId = null;
            saveContext();
            await Promise.all([
                loadWorkerItems(), loadPendingItems(), loadManagerRecords(),
                loadAssignmentRecords(), loadWorkerRecords(), refreshMetricCounts(),
            ]);
            switchView("assignment");
        } catch (error) {
            showError(error);
        }
    });
}

async function loadManagerRecords(event) {
    await loadTaskRecords(
        "/api/inspections/maintenance-records",
        "#manager-records",
        "현재 시설 관리자가 조회할 수 있는 유지보수 기록이 없습니다.",
        event?.currentTarget,
    );
}

async function loadAssignmentRecords(event) {
    await loadTaskRecords(
        "/api/assignments/records",
        "#assignment-records",
        "등록된 유지보수 작업 기록이 없습니다.",
        event?.currentTarget,
    );
}

async function loadWorkerRecords(event) {
    const workerId = valueOf("#worker-select");
    await loadTaskRecords(
        `/api/maintenance/workers/${encodeURIComponent(workerId)}/records`,
        "#worker-records",
        "현재 담당자가 배정받았던 작업 기록이 없습니다.",
        event?.currentTarget,
    );
}

async function loadTaskRecords(path, selector, emptyText, button) {
    await withBusy(button, "조회 중", async () => {
        try {
            const records = await api(path);
            renderTaskRecords(records, selector, emptyText);
        } catch (error) {
            document.querySelector(selector).innerHTML = emptyMessage("작업 기록을 불러오지 못했습니다.");
            showError(error);
        }
    });
}

function renderTaskRecords(records, selector, emptyText) {
    const container = document.querySelector(selector);
    if (!records.length) {
        container.className = "record-list empty-state";
        container.textContent = emptyText;
        return;
    }

    container.className = "record-list";
    container.innerHTML = records.map((record) => `
        <details class="record-entry">
            <summary>
                <span>
                    <strong>${escapeHtml(record.facilityName)}</strong>
                    <small>${escapeHtml(displayId(record.taskId))} · ${escapeHtml(record.resultId)}</small>
                </span>
                <span class="state-badge ${stateClass(record.state)}">${escapeHtml(labels.taskState[record.state] || record.state)}</span>
            </summary>
            <div class="record-body">
                <div class="record-meta">
                    <div><span>시설</span><strong>${escapeHtml(record.facilityId)} · ${escapeHtml(record.facilityName)}</strong></div>
                    <div><span>작업 종류</span><strong>${record.kind === "FOLLOW_UP" ? "후속 작업" : "최초 작업"}</strong></div>
                    <div><span>시설 관리자</span><strong>${escapeHtml(record.managerId)}</strong></div>
                </div>
                <div class="record-items">
                    ${record.items.map((item) => renderRecordItem(item)).join("")}
                </div>
                <div class="history-block">
                    <strong>상태 변경 이력</strong>
                    ${record.histories.length ? `
                        <ol class="history-list">
                            ${record.histories.map((history) => `
                                <li>
                                    <time>${formatDate(history.at)}</time>
                                    <span>${escapeHtml(history.content)}</span>
                                    <small>${escapeHtml(labels.taskState[history.before] || history.before)} → ${escapeHtml(labels.taskState[history.after] || history.after)}</small>
                                </li>
                            `).join("")}
                        </ol>
                    ` : `<p class="record-empty">아직 상태 변경 이력이 없습니다.</p>`}
                </div>
            </div>
        </details>
    `).join("");
}

function renderRecordItem(item) {
    const latestAssignment = item.assignments.at(-1);
    const report = latestAssignment?.workReport;
    return `
        <article class="record-item">
            <div class="record-item-heading">
                <strong>${escapeHtml(item.part)}</strong>
                <span>${escapeHtml(labels.severity[item.severity] || item.severity)}</span>
            </div>
            <p>${escapeHtml(item.observation)}</p>
            <dl>
                <div><dt>보수 필요 내용</dt><dd>${escapeHtml(item.repairNeeded)}</dd></div>
                <div><dt>담당 부서</dt><dd>${escapeHtml(item.departmentName || "미지정")}</dd></div>
                <div><dt>최근 담당자</dt><dd>${escapeHtml(latestAssignment ? `${latestAssignment.workerName} (${latestAssignment.workerId})` : "미배정")}</dd></div>
                <div><dt>처리 내용</dt><dd>${escapeHtml(report?.content || "완료 보고 없음")}</dd></div>
            </dl>
        </article>
    `;
}

async function loadReviews(event) {
    const button = event?.currentTarget;
    await withBusy(button, "조회 중", async () => {
        try {
            const reviews = await api("/api/inspections/reviews");
            document.querySelector("#review-count").textContent = reviews.length;
            renderReviewList(reviews);
            if (state.reviewTaskId) {
                const current = reviews.find((review) => review.taskId === state.reviewTaskId);
                if (current) openReview(current.taskId, false);
            } else if (state.taskId) {
                const current = reviews.find((review) => review.taskId === state.taskId);
                if (current) openReview(current.taskId, false);
            }
        } catch (error) {
            document.querySelector("#review-list").innerHTML = emptyMessage("검토 대기 목록을 불러오지 못했습니다.");
            showError(error);
        }
    });
}

function renderReviewList(reviews) {
    const container = document.querySelector("#review-list");
    if (!reviews.length) {
        container.className = "item-list empty-state";
        container.textContent = "현재 검토 대기 중인 작업이 없습니다.";
        return;
    }
    container.className = "item-list";
    container.innerHTML = reviews.map((review) => `
        <button class="list-entry ${review.taskId === state.reviewTaskId ? "selected" : ""}"
                type="button" data-review-task="${escapeHtml(review.taskId)}">
            <div class="entry-top">
                <strong>${escapeHtml(review.facilityName)}</strong>
                <span class="state-badge pending-review">검토 대기</span>
            </div>
            <p class="entry-subtitle">${escapeHtml(displayId(review.taskId))}</p>
            <div class="entry-meta">
                <span>${escapeHtml(review.facilityId)}</span>
                <span>세부 작업 ${review.itemCount}건</span>
            </div>
        </button>
    `).join("");

    container.querySelectorAll("[data-review-task]").forEach((button) => {
        button.addEventListener("click", () => {
            openReview(button.dataset.reviewTask);
            container.querySelectorAll(".list-entry").forEach((node) => node.classList.remove("selected"));
            button.classList.add("selected");
        });
    });
}

async function openReview(taskId, announceError = true) {
    try {
        const detail = await api(`/api/inspections/reviews/${encodeURIComponent(taskId)}`);
        state.reviewTaskId = taskId;
        state.taskId = taskId;
        saveContext();
        renderReviewDetail(detail);
    } catch (error) {
        if (announceError) showError(error);
    }
}

function renderReviewDetail(detail) {
    const container = document.querySelector("#review-detail");
    container.className = "review-detail";
    container.innerHTML = `
        <div class="detail-row"><span>작업 ID</span><strong>${escapeHtml(displayId(detail.taskId))}</strong></div>
        ${detail.items.map((item) => `
            <article class="review-item" data-review-item="${item.itemNo}">
                <div class="review-top">
                    <strong>${item.itemNo}. ${escapeHtml(item.part)}</strong>
                    <span class="state-badge pending-review">${escapeHtml(labels.taskState[item.state] || item.state)}</span>
                </div>
                <p>${escapeHtml(item.observation)}</p>
                <div class="review-comparison">
                    <div><span>요청한 보수</span><strong>${escapeHtml(item.repairNeeded)}</strong></div>
                    <div><span>실제 처리 내용</span><strong>${escapeHtml(item.workContent || "처리 내용 없음")}</strong></div>
                </div>
                <div class="judgment-controls">
                    <label>
                        검토 판정
                        <select class="decision-select" data-item-no="${item.itemNo}">
                            <option value="PASS">PASS</option>
                            <option value="NON_PASS">Non-Pass</option>
                        </select>
                    </label>
                    <div class="review-comparison">
                        <div><span>작업 시작</span><strong>${formatDate(item.startedAt)}</strong></div>
                        <div><span>완료 보고</span><strong>${formatDate(item.reportedAt)}</strong></div>
                    </div>
                    <div class="follow-up-fields" data-follow-up="${item.itemNo}">
                        <label class="full-width">재작업 관찰 내용<input data-field="observation" type="text"></label>
                        <label>손상 정도
                            <select data-field="severity">
                                <option value="MINOR">경미</option>
                                <option value="MODERATE" selected>보통</option>
                                <option value="SEVERE">심각</option>
                            </select>
                        </label>
                        <label>재작업 보수 내용<input data-field="repairNeeded" type="text"></label>
                    </div>
                </div>
            </article>
        `).join("")}
    `;

    container.querySelectorAll(".decision-select").forEach((select) => {
        select.addEventListener("change", () => {
            const fields = container.querySelector(`[data-follow-up="${select.dataset.itemNo}"]`);
            fields.classList.toggle("visible", select.value === "NON_PASS");
            fields.querySelectorAll("input").forEach((input) => {
                input.required = select.value === "NON_PASS";
            });
        });
    });
    document.querySelector("#submit-review").classList.remove("hidden");
}

async function submitReview(event) {
    event.preventDefault();
    if (!state.reviewTaskId) {
        showToast("먼저 검토할 작업을 선택해 주세요.", true);
        return;
    }

    const judgments = [...document.querySelectorAll("[data-review-item]")].map((item) => {
        const itemNo = Number(item.dataset.reviewItem);
        const decision = item.querySelector(".decision-select").value;
        const followUpFields = item.querySelector("[data-follow-up]");
        const followUp = decision === "NON_PASS" ? {
            observation: followUpFields.querySelector('[data-field="observation"]').value,
            severity: followUpFields.querySelector('[data-field="severity"]').value,
            repairNeeded: followUpFields.querySelector('[data-field="repairNeeded"]').value,
        } : null;
        return { itemNo, decision, followUp };
    });

    await withBusy(event.submitter, "확정 중", async () => {
        try {
            const outcome = await api(`/api/inspections/reviews/${encodeURIComponent(state.reviewTaskId)}`, {
                method: "POST",
                body: JSON.stringify({ judgments }),
            });
            if (outcome.followUpTaskId) {
                state.taskId = outcome.followUpTaskId;
                state.workItemId = `${outcome.followUpTaskId}-1`;
                showToast(`Non-Pass 후속 작업 ${displayId(outcome.followUpTaskId)}을 생성했습니다.`);
            } else {
                showToast("PASS 판정으로 유지보수 작업을 완료했습니다.");
            }
            state.reviewTaskId = null;
            state.assignmentId = null;
            saveContext();
            document.querySelector("#review-detail").className = "empty-state bordered";
            document.querySelector("#review-detail").textContent = "검토 결과가 확정되었습니다.";
            document.querySelector("#submit-review").classList.add("hidden");
            await Promise.all([
                loadReviews(), loadPendingItems(), loadManagerRecords(),
                loadAssignmentRecords(), loadWorkerRecords(), refreshMetricCounts(),
            ]);
        } catch (error) {
            showError(error);
        }
    });
}

async function refreshMetricCounts() {
    const jobs = [
        api("/api/assignments/pending-items").then((items) => {
            document.querySelector("#pending-count").textContent = items.length;
        }),
        api("/api/inspections/reviews").then((reviews) => {
            document.querySelector("#review-count").textContent = reviews.length;
        }),
    ];
    if (state.workerId) {
        jobs.push(api(`/api/maintenance/workers/${encodeURIComponent(state.workerId)}/items`).then((items) => {
            document.querySelector("#active-count").textContent = items.length;
        }));
    }
    await Promise.allSettled(jobs);
}

function saveContext() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({
        taskId: state.taskId,
        workItemId: state.workItemId,
        workerId: state.workerId,
        assignmentId: state.assignmentId,
        reviewTaskId: state.reviewTaskId,
    }));
}

function restoreContext() {
    try {
        const saved = JSON.parse(localStorage.getItem(STORAGE_KEY));
        if (saved) Object.assign(state, saved);
    } catch {
        localStorage.removeItem(STORAGE_KEY);
    }
}

async function withBusy(button, pendingLabel, operation) {
    if (!button) return operation();
    const original = button.textContent;
    button.disabled = true;
    button.textContent = pendingLabel;
    try {
        return await operation();
    } finally {
        button.disabled = false;
        button.textContent = original;
    }
}

let toastTimer;
function showToast(message, isError = false) {
    const toast = document.querySelector("#toast");
    toast.textContent = message;
    toast.className = `toast show${isError ? " error" : ""}`;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
        toast.className = "toast";
    }, 3600);
}

function showError(error) {
    console.error(error);
    const message = error?.isUserMessage
        ? error.message
        : "서버와 통신하지 못했습니다. 잠시 후 다시 시도해 주세요.";
    showToast(message, true);
}

function valueOf(selector) {
    return document.querySelector(selector).value.trim();
}

function makeResultId(prefix) {
    const unique = window.crypto?.randomUUID
        ? window.crypto.randomUUID()
        : `${Date.now()}-${Math.random().toString(16).slice(2)}`;
    return `R-${prefix}-${unique}`;
}

function formatDate(value) {
    if (!value) return "-";
    return new Intl.DateTimeFormat("ko-KR", {
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
        hour12: false,
    }).format(new Date(value));
}

function displayId(value) {
    const text = String(value ?? "");
    const match = text.match(
        /^T-([0-9a-f]{8})-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(-\d+)?$/i,
    );
    return match ? `T-${match[1]}${match[2] || ""}` : text;
}

function detailRow(name, value) {
    return `<div class="detail-row"><span>${escapeHtml(name)}</span><strong>${escapeHtml(value)}</strong></div>`;
}

function stateClass(taskState) {
    if (taskState === "IN_PROGRESS") return "in-progress";
    if (taskState === "PENDING_REVIEW") return "pending-review";
    return "";
}

function emptyMessage(message) {
    return `<div class="empty-state">${escapeHtml(message)}</div>`;
}

function escapeHtml(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#039;");
}

function cssEscape(value) {
    return window.CSS?.escape ? CSS.escape(value) : String(value).replaceAll('"', '\\"');
}
