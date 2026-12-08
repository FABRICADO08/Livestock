let medicationStockCache = [];
let editingMedicationId = null;

async function loadMedicationStock() {
    const tbody = document.getElementById('medication-stock-rows');
    if (!tbody) return;
    tbody.innerHTML = '<tr><td colspan="7" class="text-muted text-center py-4">Loading medication stock…</td></tr>';
    try {
        const response = await fetch('/api/medications');
        const data = await response.json().catch(() => []);
        if (!response.ok) throw new Error(data.error || 'Could not load medication stock');
        medicationStockCache = Array.isArray(data) ? data : [];
        renderMedicationStock();
    } catch (error) {
        tbody.innerHTML = '';
        const row = document.createElement('tr');
        const cell = document.createElement('td');
        cell.colSpan = 7;
        cell.className = 'text-danger text-center py-4';
        cell.textContent = error.message;
        row.appendChild(cell);
        tbody.appendChild(row);
    }
}

function renderMedicationStock() {
    const tbody = document.getElementById('medication-stock-rows');
    if (!tbody) return;
    tbody.innerHTML = '';
    if (medicationStockCache.length === 0) {
        const row = document.createElement('tr');
        const cell = document.createElement('td');
        cell.colSpan = 7;
        cell.className = 'text-muted text-center py-4';
        cell.textContent = 'No medication stock recorded yet.';
        row.appendChild(cell);
        tbody.appendChild(row);
        return;
    }
    medicationStockCache.forEach(item => {
        const row = document.createElement('tr');
        const product = document.createElement('td');
        const strong = document.createElement('div');
        strong.className = 'fw-semibold';
        strong.textContent = item.product_name || 'Medication';
        const small = document.createElement('div');
        small.className = 'small text-muted';
        small.textContent = item.supplier || 'Supplier not recorded';
        product.append(strong, small);
        const batch = document.createElement('td');
        batch.textContent = item.batch_number || '—';
        const quantity = document.createElement('td');
        quantity.textContent = `${item.quantity} ${item.unit || ''}`;
        const expiry = document.createElement('td');
        expiry.textContent = item.expiry_date || '—';
        const supplier = document.createElement('td');
        supplier.textContent = item.supplier || '—';
        const status = document.createElement('td');
        const badge = document.createElement('span');
        badge.className = 'badge ' + (item.status === 'EXPIRED' ? 'bg-danger' : item.status === 'EXPIRING_SOON' ? 'bg-warning text-dark' : item.status === 'LOW_STOCK' ? 'bg-info text-dark' : 'bg-success');
        badge.textContent = item.status === 'OK' ? 'In stock' : (item.status || 'In stock').replaceAll('_', ' ');
        status.appendChild(badge);
        const actions = document.createElement('td');
        actions.className = 'text-end';
        const movements = document.createElement('button');
        movements.className = 'btn btn-sm btn-outline-success me-1';
        movements.textContent = 'Movements';
        movements.addEventListener('click', () => openMedicationMovements(item));
        const edit = document.createElement('button');
        edit.className = 'btn btn-sm btn-outline-primary me-1';
        edit.textContent = 'Edit';
        edit.addEventListener('click', () => openMedicationModal(item));
        const remove = document.createElement('button');
        remove.className = 'btn btn-sm btn-outline-secondary';
        remove.textContent = 'Archive';
        remove.addEventListener('click', () => deleteMedicationStock(item.id));
        actions.append(movements, edit, remove);
        row.append(product, batch, quantity, expiry, supplier, status, actions);
        tbody.appendChild(row);
    });
}

function openMedicationModal(item = null) {
    editingMedicationId = item?.id || null;
    document.getElementById('medication-id').value = editingMedicationId || '';
    document.getElementById('medication-name').value = item?.product_name || '';
    document.getElementById('medication-batch').value = item?.batch_number || '';
    document.getElementById('medication-quantity').value = item?.quantity ?? '';
    document.getElementById('medication-unit').value = item?.unit || '';
    document.getElementById('medication-expiry').value = item?.expiry_date || '';
    document.getElementById('medication-supplier').value = item?.supplier || '';
    document.getElementById('medication-threshold').value = item?.low_stock_threshold ?? 0;
    document.querySelector('#medicationModal .modal-title').textContent = item ? 'Edit medication stock' : 'Add medication stock';
    document.getElementById('save-medication-btn').textContent = item ? 'Update medication' : 'Save medication';
    bootstrap.Modal.getOrCreateInstance(document.getElementById('medicationModal')).show();
}

async function saveMedicationStock() {
    const button = document.getElementById('save-medication-btn');
    button.disabled = true;
    try {
        const body = {
            product_name: document.getElementById('medication-name').value.trim(),
            batch_number: document.getElementById('medication-batch').value.trim(),
            quantity: Number(document.getElementById('medication-quantity').value),
            unit: document.getElementById('medication-unit').value.trim(),
            expiry_date: document.getElementById('medication-expiry').value,
            supplier: document.getElementById('medication-supplier').value.trim() || null,
            low_stock_threshold: Number(document.getElementById('medication-threshold').value || 0)
        };
        const id = editingMedicationId;
        const response = await fetch('/api/medications' + (id ? '/' + encodeURIComponent(id) : ''), {
            method: id ? 'PUT' : 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(result.error || 'Could not save medication stock');
        bootstrap.Modal.getOrCreateInstance(document.getElementById('medicationModal')).hide();
        showAlert(id ? 'Medication stock updated.' : 'Medication stock added.', 'success');
        await loadMedicationStock();
    } catch (error) {
        showAlert(error.message, 'danger');
    } finally {
        button.disabled = false;
    }
}

async function deleteMedicationStock(id) {
    if (!window.confirm('Archive this medication item? Movement and treatment history will be retained.')) return;
    try {
        const response = await fetch('/api/medications/' + encodeURIComponent(id), { method: 'DELETE' });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(result.error || 'Could not delete medication stock');
        showAlert('Medication stock item archived.', 'success');
        await loadMedicationStock();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('add-medication-btn')?.addEventListener('click', () => openMedicationModal());
    document.getElementById('save-medication-btn')?.addEventListener('click', saveMedicationStock);
});


async function openMedicationMovements(item) {
    try {
        const response = await fetch('/api/medications/' + encodeURIComponent(item.id) + '/movements');
        const movements = await response.json().catch(() => []);
        if (!response.ok) throw new Error(movements.error || 'Could not load stock movements');
        const modalId = 'medicationMovementsModal';
        document.getElementById(modalId)?.remove();
        const modalElement = document.createElement('div');
        modalElement.className = 'modal fade';
        modalElement.id = modalId;
        modalElement.tabIndex = -1;
        modalElement.innerHTML = `
            <div class="modal-dialog modal-lg"><div class="modal-content">
                <div class="modal-header"><h5 class="modal-title">Movements · ${escapeProfileText(item.product_name)}</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
                <div class="modal-body">
                    <div class="small text-muted mb-3">Current balance: <strong>${item.quantity} ${escapeProfileText(item.unit)}</strong></div>
                    <div class="table-responsive mb-3"><table class="table table-sm"><thead><tr><th>Date</th><th>Movement</th><th class="text-end">Change</th><th>Camp / group</th><th>Notes</th></tr></thead><tbody id="medication-movement-rows"></tbody></table></div>
                    <h6>Record a movement</h6>
                    <form id="medication-movement-form">
                        <div class="row g-2">
                            <div class="col-md-4"><label class="form-label">Type</label><select id="med-movement-type" class="form-select"><option value="RECEIPT">Receipt</option><option value="USAGE">Usage</option><option value="WASTAGE">Wastage</option><option value="ADJUSTMENT">Adjustment (+/-)</option></select></div>
                            <div class="col-md-4"><label class="form-label">Quantity</label><input id="med-movement-quantity" class="form-control" type="number" step="0.001" required></div>
                            <div class="col-md-4"><label class="form-label">Date</label><input id="med-movement-date" class="form-control" type="date" value="${new Date().toISOString().slice(0,10)}" required></div>
                            <div class="col-md-6"><label class="form-label">Supplier</label><input id="med-movement-supplier" class="form-control" value="${escapeProfileText(item.supplier || '')}"></div>
                            <div class="col-md-6"><label class="form-label">Reference</label><input id="med-movement-reference" class="form-control"></div>
                            <div class="col-md-6"><label class="form-label">Animal ID (optional)</label><input id="med-movement-animal" class="form-control"></div>
                            <div class="col-md-6"><label class="form-label">Camp / group (optional)</label><input id="med-movement-camp" class="form-control"></div>
                            <div class="col-12"><label class="form-label">Notes</label><input id="med-movement-notes" class="form-control"></div>
                        </div>
                        <div id="med-movement-error" class="text-danger small mt-2"></div>
                        <button class="btn btn-primary mt-3" type="submit">Save movement</button>
                    </form>
                </div>
            </div></div>`;
        document.body.appendChild(modalElement);
        const tbody = modalElement.querySelector('#medication-movement-rows');
        if (!movements.length) {
            const row = document.createElement('tr');
            row.innerHTML = '<td colspan="5" class="text-muted">No movements recorded.</td>';
            tbody.appendChild(row);
        } else movements.forEach(movement => {
            const row = document.createElement('tr');
            [movement.movement_date, movement.movement_type, movement.quantity_delta,
                movement.camp_reference || '—', movement.notes || '—'].forEach((value, index) => {
                const cell = document.createElement('td');
                cell.textContent = value ?? '';
                if (index === 2) cell.className = 'text-end';
                row.appendChild(cell);
            });
            tbody.appendChild(row);
        });
        modalElement.querySelector('#medication-movement-form').addEventListener('submit', async event => {
            event.preventDefault();
            const button = event.submitter;
            button.disabled = true;
            const payload = {
                movement_type: modalElement.querySelector('#med-movement-type').value,
                quantity: modalElement.querySelector('#med-movement-quantity').value,
                movement_date: modalElement.querySelector('#med-movement-date').value,
                supplier: modalElement.querySelector('#med-movement-supplier').value.trim() || null,
                reference: modalElement.querySelector('#med-movement-reference').value.trim() || null,
                livestock_id: modalElement.querySelector('#med-movement-animal').value.trim() || null,
                camp_reference: modalElement.querySelector('#med-movement-camp').value.trim() || null,
                notes: modalElement.querySelector('#med-movement-notes').value.trim() || null
            };
            try {
                const save = await fetch('/api/medications/' + encodeURIComponent(item.id) + '/movements', {
                    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload)
                });
                const result = await save.json().catch(() => ({}));
                if (!save.ok) throw new Error(result.error || 'Could not save movement');
                bootstrap.Modal.getInstance(modalElement)?.hide();
                await loadMedicationStock();
            } catch (error) {
                modalElement.querySelector('#med-movement-error').textContent = error.message || 'Could not save movement';
            } finally { button.disabled = false; }
        });
        new bootstrap.Modal(modalElement).show();
    } catch (error) {
        showAlert(error.message || 'Could not load stock movements', 'danger');
    }
}
