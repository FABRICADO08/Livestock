let medicationStockCache = [];
let editingMedicationId = null;
let activeFirebaseMedicationRepository = null;
let selectedMedicationMovementId = null;

async function getFirebaseMedicationRepository() {
    if (typeof getFirebaseAnimalRepository !== "function") return null;
    const animalAccess = await getFirebaseAnimalRepository();
    return animalAccess ? import("./firebase-medication-repository.js") : null;
}

async function loadMedicationStock() {
    const tbody = document.getElementById('medication-stock-rows');
    if (!tbody) return;
    tbody.innerHTML = '<tr><td colspan="7" class="text-muted text-center py-4">Loading medication stock…</td></tr>';
    try {
        activeFirebaseMedicationRepository = await getFirebaseMedicationRepository();
        if (activeFirebaseMedicationRepository) {
            medicationStockCache = await activeFirebaseMedicationRepository.listMyMedicationStocks();
            renderMedicationStock();
            return;
        }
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
        const edit = document.createElement('button');
        edit.className = 'btn btn-sm btn-outline-primary me-2';
        edit.textContent = 'Edit';
        edit.addEventListener('click', () => openMedicationModal(item));
        actions.appendChild(edit);
        if (activeFirebaseMedicationRepository) {
            const adjust = document.createElement('button');
            adjust.className = 'btn btn-sm btn-outline-success me-2';
            adjust.textContent = 'Adjust';
            adjust.addEventListener('click', () => openMedicationMovementModal(item));
            const history = document.createElement('button');
            history.className = 'btn btn-sm btn-outline-secondary';
            history.textContent = 'History';
            history.addEventListener('click', () => viewMedicationMovements(item));
            actions.append(adjust, history);
        } else {
            const remove = document.createElement('button');
            remove.className = 'btn btn-sm btn-outline-danger';
            remove.textContent = 'Delete';
            remove.addEventListener('click', () => deleteMedicationStock(item.id));
            actions.appendChild(remove);
        }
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
    const quantityInput = document.getElementById('medication-quantity');
    quantityInput.readOnly = !!item && !!activeFirebaseMedicationRepository;
    quantityInput.title = quantityInput.readOnly ? 'Use Adjust to record stock movements; the balance is maintained by the trusted backend.' : '';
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
        if (!body.product_name || !body.batch_number || !body.unit || !body.expiry_date
            || document.getElementById('medication-quantity').value.trim() === ''
            || !Number.isFinite(body.quantity) || body.quantity < 0
            || !Number.isFinite(body.low_stock_threshold) || body.low_stock_threshold < 0) {
            throw new Error('Complete the required fields and enter valid non-negative quantities.');
        }
        const id = editingMedicationId;
        if (activeFirebaseMedicationRepository) {
            if (id) await activeFirebaseMedicationRepository.updateMyMedicationStock(id, body);
            else await activeFirebaseMedicationRepository.createMyMedicationStock(body);
        } else {
            const response = await fetch('/api/medications' + (id ? '/' + encodeURIComponent(id) : ''), {
                method: id ? 'PUT' : 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(body)
            });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.error || 'Could not save medication stock');
        }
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
    if (activeFirebaseMedicationRepository) {
        showAlert('Medication stock deletion is disabled while movement history is retained.', 'warning');
        return;
    }
    if (!window.confirm('Delete this medication stock item? Products linked to treatment history cannot be deleted.')) return;
    try {
        const response = await fetch('/api/medications/' + encodeURIComponent(id), { method: 'DELETE' });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(result.error || 'Could not delete medication stock');
        showAlert('Medication stock item deleted.', 'success');
        await loadMedicationStock();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

function openMedicationMovementModal(item) {
    selectedMedicationMovementId = item.id;
    document.getElementById('medication-movement-title').textContent = `${item.product_name} · ${item.batch_number}`;
    document.getElementById('medication-movement-type').value = 'RECEIPT';
    document.getElementById('medication-movement-quantity').value = '';
    document.getElementById('medication-movement-note').value = '';
    bootstrap.Modal.getOrCreateInstance(document.getElementById('medicationMovementModal')).show();
}

async function saveMedicationMovement() {
    const button = document.getElementById('save-medication-movement-btn');
    button.disabled = true;
    try {
        if (!activeFirebaseMedicationRepository || !selectedMedicationMovementId) {
            throw new Error('Firebase medication stock is not active.');
        }
        const type = document.getElementById('medication-movement-type').value;
        let quantity = Number(document.getElementById('medication-movement-quantity').value);
        if (!Number.isFinite(quantity) || quantity <= 0) throw new Error('Enter a quantity greater than zero.');
        if (type === 'WASTAGE') quantity = -quantity;
        const note = document.getElementById('medication-movement-note').value.trim();
        await activeFirebaseMedicationRepository.adjustMyMedicationStock(selectedMedicationMovementId, type, quantity, note);
        bootstrap.Modal.getOrCreateInstance(document.getElementById('medicationMovementModal')).hide();
        showAlert('Medication stock movement recorded.', 'success');
        await loadMedicationStock();
    } catch (error) {
        showAlert(error.message, 'danger');
    } finally {
        button.disabled = false;
    }
}

async function viewMedicationMovements(item) {
    try {
        if (!activeFirebaseMedicationRepository) throw new Error('Firebase medication stock is not active.');
        const entries = await activeFirebaseMedicationRepository.listMyMedicationMovements(item.id);
        const body = document.getElementById('medication-movement-history-rows');
        body.replaceChildren();
        if (!entries.length) {
            const row = document.createElement('tr');
            const cell = document.createElement('td');
            cell.colSpan = 5;
            cell.className = 'text-muted text-center py-3';
            cell.textContent = 'No stock movements recorded.';
            row.appendChild(cell);
            body.appendChild(row);
        } else {
            entries.forEach(entry => {
                const row = document.createElement('tr');
                [entry.changed_at ? new Date(entry.changed_at).toLocaleString() : '—',
                    entry.type, entry.quantity_delta, entry.quantity_after, entry.note || '—'].forEach(value => {
                    const cell = document.createElement('td');
                    cell.textContent = String(value);
                    row.appendChild(cell);
                });
                body.appendChild(row);
            });
        }
        bootstrap.Modal.getOrCreateInstance(document.getElementById('medicationMovementHistoryModal')).show();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('add-medication-btn')?.addEventListener('click', () => openMedicationModal());
    document.getElementById('save-medication-btn')?.addEventListener('click', saveMedicationStock);
    document.getElementById('save-medication-movement-btn')?.addEventListener('click', saveMedicationMovement);
});
