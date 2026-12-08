/**
 * Financial summary, valuation, and export views for livestock detail screens.
 * Loaded after livestock-views.js so these global handlers can use its shared page state.
 */

async function loadAnimalFinancialSummary(animal) {
    const container = document.getElementById('detail-financial-summary');
    if (!container) return;
    container.textContent = 'Loading financial summary…';
    try {
        const response = await fetch(`/api/livestock/${encodeURIComponent(animal.id)}/financial-summary`);
        const data = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(data.message || 'Financial summary unavailable');
        container.innerHTML = '';
        const actualHeading = document.createElement('h6');
        actualHeading.className = 'mt-2';
        actualHeading.textContent = 'Actual transactions';
        container.appendChild(actualHeading);
        const actual = data.actual_totals_by_currency || {};
        if (!Object.keys(actual).length) {
            const empty = document.createElement('div');
            empty.className = 'text-muted mb-3';
            empty.textContent = 'No actual income or expense transactions are linked to this animal.';
            container.appendChild(empty);
        }
        Object.entries(actual).forEach(([currency, totals]) => {
            const card = document.createElement('div');
            card.className = 'border rounded p-2 mb-2';
            card.innerHTML = `<div class="fw-semibold mb-1">${escapeProfileText(currency)} actual cash flow</div>
                <div class="d-flex flex-wrap gap-3"><span class="text-success">Income: ${formatFinancialAmount(totals.income, currency)}</span>
                <span class="text-danger">Costs: ${formatFinancialAmount(totals.expenses, currency)}</span>
                <strong>Realized net: ${formatFinancialAmount(totals.realized_net, currency)}</strong></div>`;
            container.appendChild(card);
        });
        const actualRows = document.createElement('div');
        actualRows.className = 'table-responsive mb-3';
        const actualItems = data.actual_transactions || [];
        if (actualItems.length) {
            const table = document.createElement('table');
            table.className = 'table table-sm';
            table.innerHTML = '<thead><tr><th>Date</th><th>Type</th><th>Category</th><th>Source</th><th class="text-end">Amount</th></tr></thead>';
            const tbody = document.createElement('tbody');
            actualItems.forEach(item => {
                const row = document.createElement('tr');
                [item.transaction_date, item.type, item.category, item.source,
                    formatFinancialAmount(item.amount, item.currency)].forEach((value, index) => {
                    const cell = document.createElement('td');
                    cell.textContent = value ?? '';
                    if (index === 4) cell.className = 'text-end';
                    row.appendChild(cell);
                });
                tbody.appendChild(row);
            });
            table.appendChild(tbody);
            actualRows.appendChild(table);
            container.appendChild(actualRows);
        }

        const estimateHeading = document.createElement('h6');
        estimateHeading.textContent = 'Estimated valuations (not actual income)';
        container.appendChild(estimateHeading);
        const valuations = data.estimated_valuations || [];
        if (!valuations.length) {
            const empty = document.createElement('div');
            empty.className = 'text-muted mb-2';
            empty.textContent = 'No estimated valuation has been recorded.';
            container.appendChild(empty);
        }
        valuations.forEach(valuation => {
            const row = document.createElement('div');
            row.className = 'd-flex justify-content-between align-items-center border rounded p-2 mb-2 gap-2';
            const details = document.createElement('div');
            details.innerHTML = `<div class="fw-semibold">${formatFinancialAmount(valuation.estimated_value, valuation.currency)}</div>
                <div class="small text-muted">${escapeProfileText(valuation.valuation_date)} · ${escapeProfileText(valuation.source)}</div>`;
            const edit = document.createElement('button');
            edit.className = 'btn btn-sm btn-outline-secondary';
            edit.textContent = 'Edit';
            edit.addEventListener('click', () => openAnimalValuationModal(animal, valuation));
            row.append(details, edit);
            container.appendChild(row);
        });

        const profitabilityHeading = document.createElement('h6');
        profitabilityHeading.textContent = 'Estimated position (not realized profit)';
        container.appendChild(profitabilityHeading);
        Object.entries(data.profitability_by_currency || {}).forEach(([currency, result]) => {
            if (result.estimated_value == null) return;
            const line = document.createElement('div');
            line.className = 'border rounded p-2 mb-2';
            line.textContent = `${currency} estimated value ${formatFinancialAmount(result.estimated_value, currency)} less actual costs = ${formatFinancialAmount(result.estimated_value_less_costs, currency)}`;
            container.appendChild(line);
        });

        const note = document.createElement('div');
        note.className = 'small text-muted mt-2';
        note.textContent = 'Actual cash income and costs are calculated from transactions. Estimated market value is kept separate and is not counted as revenue or realized profit.';
        container.appendChild(note);
    } catch (error) {
        container.textContent = error.message || 'Financial summary unavailable.';
    }
}

function formatFinancialAmount(amount, currency) {
    const value = Number(amount || 0);
    try {
        return new Intl.NumberFormat(undefined, { style: 'currency', currency }).format(value);
    } catch (_) {
        return `${currency} ${value.toFixed(2)}`;
    }
}

function openAnimalValuationModal(animal, existing = null) {
    const modalId = 'animalValuationModal';
    document.getElementById(modalId)?.remove();
    const modalElement = document.createElement('div');
    modalElement.className = 'modal fade';
    modalElement.id = modalId;
    modalElement.tabIndex = -1;
    modalElement.innerHTML = `
        <div class="modal-dialog"><div class="modal-content">
            <div class="modal-header"><h5 class="modal-title">${existing ? 'Update estimated valuation' : 'Record estimated valuation'}</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <form id="animal-valuation-form">
                <div class="modal-body">
                    <div class="mb-3"><label class="form-label">Estimated value *</label><input id="valuation-value" type="number" min="0.01" step="0.01" class="form-control" required value="${existing?.estimated_value ?? ''}"></div>
                    <div class="mb-3"><label class="form-label">Currency</label><input id="valuation-currency" class="form-control" maxlength="3" required value="${existing?.currency || 'ZAR'}"></div>
                    <div class="mb-3"><label class="form-label">Valuation date *</label><input id="valuation-date" type="date" class="form-control" required value="${existing?.valuation_date || new Date().toISOString().slice(0,10)}"></div>
                    <div class="mb-3"><label class="form-label">Source / basis *</label><input id="valuation-source" class="form-control" maxlength="180" required placeholder="e.g. Local market estimate, appraisal" value="${escapeProfileText(existing?.source || '')}"></div>
                    <div class="small text-muted">This is an estimate, not an actual sale or cash receipt.</div>
                    <div id="valuation-error" class="text-danger small mt-2"></div>
                </div>
                <div class="modal-footer"><button type="button" class="btn btn-outline-secondary" data-bs-dismiss="modal">Cancel</button><button type="submit" class="btn btn-primary">Save valuation</button></div>
            </form>
        </div></div>`;
    document.body.appendChild(modalElement);
    const modal = new bootstrap.Modal(modalElement);
    modalElement.querySelector('#animal-valuation-form').addEventListener('submit', async event => {
        event.preventDefault();
        const payload = {
            estimated_value: document.getElementById('valuation-value').value,
            currency: document.getElementById('valuation-currency').value.trim().toUpperCase() || 'ZAR',
            valuation_date: document.getElementById('valuation-date').value,
            source: document.getElementById('valuation-source').value.trim()
        };
        try {
            const url = existing
                ? `/api/livestock/${encodeURIComponent(animal.id)}/valuations/${encodeURIComponent(existing.id)}`
                : `/api/livestock/${encodeURIComponent(animal.id)}/valuations`;
            const response = await fetch(url, {
                method: existing ? 'PUT' : 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.message || 'Could not save valuation');
            modal.hide();
            loadAnimalFinancialSummary(animal);
        } catch (error) {
            document.getElementById('valuation-error').textContent = error.message || 'Could not save valuation';
        }
    });
    modal.show();
}

async function exportAnimalFinancialReport(animal) {
    if (typeof XLSX === 'undefined') {
        showAlert('Excel export is unavailable in this browser session.', 'danger');
        return;
    }
    try {
        const response = await fetch(`/api/livestock/${encodeURIComponent(animal.id)}/financial-summary`);
        const data = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(data.message || 'Could not load financial report');
        const workbook = XLSX.utils.book_new();
        const actualRows = (data.actual_transactions || []).map(item => ({
            Date: item.transaction_date,
            Type: item.type,
            Category: item.category,
            Source: item.source,
            Currency: item.currency,
            Amount: item.amount,
            Description: item.description || '',
            Supplier: item.supplier || ''
        }));
        const valuationRows = (data.estimated_valuations || []).map(item => ({
            'Valuation Date': item.valuation_date,
            Currency: item.currency,
            'Estimated Value': item.estimated_value,
            Source: item.source,
            Classification: 'Estimate — not actual income'
        }));
        const summaryRows = [];
        Object.entries(data.actual_totals_by_currency || {}).forEach(([currency, totals]) => {
            summaryRows.push({ Section: 'ACTUAL', Currency: currency, Income: totals.income, Costs: totals.expenses, 'Realized Net': totals.realized_net });
        });
        (data.estimated_valuations || []).forEach(item => {
            summaryRows.push({ Section: 'ESTIMATED VALUATION', Currency: item.currency, 'Estimated Value': item.estimated_value, Date: item.valuation_date, Source: item.source });
        });
        XLSX.utils.book_append_sheet(workbook, XLSX.utils.json_to_sheet(summaryRows), 'Summary');
        XLSX.utils.book_append_sheet(workbook, XLSX.utils.json_to_sheet(actualRows), 'Actual Transactions');
        XLSX.utils.book_append_sheet(workbook, XLSX.utils.json_to_sheet(valuationRows), 'Estimated Valuations');
        XLSX.writeFile(workbook, `animal-financial-report-${animal.id}.xlsx`);
    } catch (error) {
        showAlert(error.message || 'Could not export financial report', 'danger');
    }
}
