let activeWeightAnimal = null;
let activeWeightRecords = [];
let weightHistoryChart = null;

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('view-weight-btn')?.addEventListener('click', () => {
        if (currentDetailAnimal) openWeightHistory(currentDetailAnimal);
    });

    document.getElementById('weight-record-form')?.addEventListener('submit', saveWeightRecord);
    document.getElementById('cancel-weight-edit-btn')?.addEventListener('click', () => resetWeightForm());
    document.getElementById('weight-history-list')?.addEventListener('click', event => {
        const edit = event.target.closest('[data-edit-weight]');
        if (edit) {
            const record = activeWeightRecords.find(item => item.id === edit.dataset.editWeight);
            if (record) populateWeightForm(record);
            return;
        }
        const remove = event.target.closest('[data-delete-weight]');
        if (remove) removeWeightRecord(remove.dataset.deleteWeight);
    });
});

function openWeightHistory(animal) {
    activeWeightAnimal = animal;
    const label = [animal.species, animal.breed, animal.id_tag || animal.id].filter(Boolean).join(' · ');
    document.getElementById('weight-animal-label').textContent = label;
    resetWeightForm();
    bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
    bootstrap.Modal.getOrCreateInstance(document.getElementById('weightHistoryModal')).show();
    loadWeightHistory();
}

async function loadWeightHistory() {
    if (!activeWeightAnimal) return;
    const list = document.getElementById('weight-history-list');
    list.innerHTML = '<p class="text-muted">Loading measurements…</p>';
    try {
        if (activeWeightAnimal.firebaseOwned) {
            const repository = await import("./firebase-weight-repository.js");
            activeWeightRecords = await repository.listMyWeightRecords(activeWeightAnimal.id);
        } else {
            const response = await fetch('/api/livestock/' + encodeURIComponent(activeWeightAnimal.id) + '/weights');
            const result = await response.json().catch(() => []);
            if (!response.ok) throw new Error(result.error || 'Could not load weight history');
            activeWeightRecords = Array.isArray(result) ? result : [];
        }
        activeWeightRecords.sort((a, b) => String(a.measured_at).localeCompare(String(b.measured_at)));
        renderWeightHistoryChart();
        renderWeightHistoryList();
        const latest = activeWeightRecords[activeWeightRecords.length - 1];
        activeWeightAnimal.weight = latest ? latest.weight_kg : null;
        document.getElementById('weight-latest-label').textContent = latest
            ? 'Latest recorded weight: ' + Number(latest.weight).toFixed(1) + ' ' + latest.unit + ' (' + Number(latest.weight_kg).toFixed(1) + ' kg)'
            : 'No weight measurements recorded yet.';
    } catch (error) {
        list.innerHTML = '<p class="text-danger">Could not load weight history.</p>';
        showAlert(error.message, 'danger');
    }
}

function renderWeightHistoryChart() {
    const canvas = document.getElementById('weight-history-chart');
    const empty = document.getElementById('weight-chart-empty');
    const points = activeWeightRecords.filter(r => Number.isFinite(Number(r.weight_kg)));
    if (weightHistoryChart) {
        weightHistoryChart.destroy();
        weightHistoryChart = null;
    }
    if (!points.length) {
        canvas.classList.add('d-none');
        empty.classList.remove('d-none');
        return;
    }
    canvas.classList.remove('d-none');
    empty.classList.add('d-none');
    weightHistoryChart = new Chart(canvas.getContext('2d'), {
        type: 'line',
        data: {
            labels: points.map(r => r.measured_at),
            datasets: [{
                label: 'Weight (kg)',
                data: points.map(r => Number(r.weight_kg)),
                borderColor: '#2563eb',
                backgroundColor: 'rgba(37, 99, 235, 0.12)',
                pointRadius: 4,
                pointHoverRadius: 6,
                tension: 0.25,
                fill: true
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: { legend: { display: true } },
            scales: {
                x: { title: { display: true, text: 'Measurement date' } },
                y: { beginAtZero: false, title: { display: true, text: 'Kilograms (kg)' } }
            }
        }
    });
}

function renderWeightHistoryList() {
    const list = document.getElementById('weight-history-list');
    if (!activeWeightRecords.length) {
        list.innerHTML = '<p class="text-muted">No measurements recorded yet. Add the first one above.</p>';
        return;
    }
    list.innerHTML = activeWeightRecords.slice().reverse().map(record => {
        const auditLabel = Array.isArray(record.change_history) && record.change_history.length
            ? '<span class="badge bg-secondary ms-2">Edited history retained</span>' : '';
        return `
            <div class="card">
                <div class="card-body py-2">
                    <div class="d-flex justify-content-between align-items-start gap-2 flex-wrap">
                        <div>
                            <strong>${escapeProfileText(record.measured_at || '')} · ${Number(record.weight).toFixed(1)} ${escapeProfileText(record.unit || 'kg')}</strong>
                            ${auditLabel}
                            ${record.source ? `<div class="small text-muted">Source: ${escapeProfileText(record.source)}</div>` : ''}
                            ${record.notes ? `<div class="small">${escapeProfileText(record.notes)}</div>` : ''}
                        </div>
                        <div class="d-flex gap-1">
                            <button type="button" class="btn btn-sm btn-outline-primary" data-edit-weight="${escapeProfileText(record.id)}">Edit</button>
                            <button type="button" class="btn btn-sm btn-outline-danger" data-delete-weight="${escapeProfileText(record.id)}">Remove</button>
                        </div>
                    </div>
                </div>
            </div>`;
    }).join('');
}

function populateWeightForm(record) {
    document.getElementById('weight-record-id').value = record.id;
    document.getElementById('weight-value').value = record.weight;
    document.getElementById('weight-unit').value = record.unit || 'kg';
    document.getElementById('weight-date').value = record.measured_at || '';
    document.getElementById('weight-source').value = record.source || '';
    document.getElementById('weight-notes').value = record.notes || '';
    document.getElementById('save-weight-record-btn').textContent = 'Save correction';
    document.getElementById('cancel-weight-edit-btn').classList.remove('d-none');
}

function resetWeightForm() {
    document.getElementById('weight-record-form')?.reset();
    document.getElementById('weight-record-id').value = '';
    document.getElementById('weight-unit').value = 'kg';
    const today = new Date().toISOString().slice(0, 10);
    document.getElementById('weight-date').value = today;
    document.getElementById('weight-date').max = today;
    document.getElementById('save-weight-record-btn').textContent = 'Save measurement';
    document.getElementById('cancel-weight-edit-btn').classList.add('d-none');
}

async function saveWeightRecord(event) {
    event.preventDefault();
    if (!activeWeightAnimal) return;
    const id = document.getElementById('weight-record-id').value;
    const weight = Number(document.getElementById('weight-value').value);
    const unit = document.getElementById('weight-unit').value;
    const measuredAt = document.getElementById('weight-date').value;
    if (!Number.isFinite(weight) || weight <= 0 || !measuredAt) {
        showAlert('Enter a positive weight and measurement date.', 'warning');
        return;
    }
    const button = document.getElementById('save-weight-record-btn');
    button.disabled = true;
    const body = {
        weight,
        unit,
        measured_at: measuredAt,
        source: document.getElementById('weight-source').value.trim() || null,
        notes: document.getElementById('weight-notes').value.trim() || null
    };
    try {
        if (activeWeightAnimal.firebaseOwned) {
            const repository = await import("./firebase-weight-repository.js");
            await repository.saveMyWeightRecord(activeWeightAnimal.id, id || null, body);
        } else {
            const response = await fetch('/api/livestock/' + encodeURIComponent(activeWeightAnimal.id) + '/weights'
                + (id ? '/' + encodeURIComponent(id) : ''), {
                method: id ? 'PUT' : 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(body)
            });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.error || 'Could not save weight measurement');
        }
        showAlert(id ? 'Weight measurement corrected. Previous values were retained in the audit history.' : 'Weight measurement saved.', 'success');
        resetWeightForm();
        await loadWeightHistory();
    } catch (error) {
        showAlert(error.message, 'danger');
    } finally {
        button.disabled = false;
    }
}

async function removeWeightRecord(recordId) {
    if (!activeWeightAnimal || !confirm('Remove this measurement from the active history? The audit record will be retained.')) return;
    try {
        if (activeWeightAnimal.firebaseOwned) {
            const repository = await import("./firebase-weight-repository.js");
            await repository.removeMyWeightRecord(activeWeightAnimal.id, recordId);
        } else {
            const response = await fetch('/api/livestock/' + encodeURIComponent(activeWeightAnimal.id)
                + '/weights/' + encodeURIComponent(recordId), { method: 'DELETE' });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.error || 'Could not remove measurement');
        }
        showAlert('Measurement removed. Its audit history was retained.', 'success');
        if (document.getElementById('weight-record-id').value === recordId) resetWeightForm();
        await loadWeightHistory();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}
