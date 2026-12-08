(() => {
    'use strict';

    let products = [];
    let animals = [];

    document.addEventListener('DOMContentLoaded', () => {
        if (typeof VIEW_TITLES !== 'undefined') {
            VIEW_TITLES.medications = ['Medication Inventory', 'Manage veterinary stock and treatment withdrawal periods'];
        }
        document.querySelectorAll('[data-view="medications"]').forEach(link => {
            link.addEventListener('click', () => {
                if (typeof switchView === 'function') switchView('medications');
                load();
            });
        });
        document.getElementById('medication-refresh')?.addEventListener('click', load);
        const treatmentDate = document.getElementById('treatment-date');
        if (treatmentDate) treatmentDate.value = new Date().toISOString().slice(0, 10);
        document.getElementById('medication-product-form')?.addEventListener('submit', saveProduct);
        document.getElementById('medication-treatment-form')?.addEventListener('submit', recordTreatment);
        document.getElementById('medication-product-cancel')?.addEventListener('click', resetProductForm);
    });

    async function api(url, options = {}) {
        const response = await fetch(url, {
            credentials: 'same-origin',
            ...options,
            headers: { 'Content-Type': 'application/json', ...(options.headers || {}) }
        });
        const body = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(body.message || body.error || 'Request failed');
        return body;
    }

    async function load() {
        const status = document.getElementById('medication-status');
        if (status) status.textContent = 'Loading inventory…';
        try {
            [products, animals] = await Promise.all([
                api('/api/medications/'),
                api('/api/livestock/?status=ACTIVE')
            ]);
            renderProducts();
            populateTreatmentOptions();
            const warnings = await api('/api/medications/withdrawals');
            renderWarnings(warnings);
            if (status) status.textContent = products.length + ' medication product(s)';
        } catch (error) {
            if (status) status.textContent = error.message;
        }
    }

    function renderProducts() {
        const body = document.getElementById('medication-table-body');
        if (!body) return;
        if (!products.length) {
            body.innerHTML = '<tr><td colspan="7" class="text-center text-muted py-4">No medication products yet. Add your first product above.</td></tr>';
            return;
        }
        body.innerHTML = products.map(p => {
            const flags = [];
            if (p.expired) flags.push('<span class="badge bg-danger">Expired</span>');
            else if (p.expiring_soon) flags.push('<span class="badge bg-warning text-dark">Expiring soon</span>');
            if (p.low_stock) flags.push('<span class="badge bg-warning text-dark">Low stock</span>');
            return `<tr>
                <td>${escapeHtml(p.product_name)}</td><td>${escapeHtml(p.batch_number || '—')}</td>
                <td>${Number(p.quantity).toLocaleString()} ${escapeHtml(p.unit)}</td>
                <td>${escapeHtml(p.expiry_date || '—')}</td><td>${escapeHtml(p.supplier || '—')}</td>
                <td>${flags.join(' ') || '<span class="text-success">OK</span>'}</td>
                <td><button class="btn btn-sm btn-outline-primary" data-edit-med="${p.id}">Edit</button>
                <button class="btn btn-sm btn-outline-danger" data-delete-med="${p.id}">Delete</button></td>
            </tr>`;
        }).join('');
        body.querySelectorAll('[data-edit-med]').forEach(b => b.addEventListener('click', () => editProduct(b.dataset.editMed)));
        body.querySelectorAll('[data-delete-med]').forEach(b => b.addEventListener('click', () => deleteProduct(b.dataset.deleteMed)));
    }

    function populateTreatmentOptions() {
        const productSelect = document.getElementById('treatment-product');
        const animalSelect = document.getElementById('treatment-animal');
        if (productSelect) productSelect.innerHTML = '<option value="">Select medication</option>' + products
            .filter(p => !p.expired).map(p => `<option value="${p.id}">${escapeHtml(p.product_name)} — ${p.quantity} ${escapeHtml(p.unit)} available</option>`).join('');
        if (animalSelect) animalSelect.innerHTML = '<option value="">Select animal</option>' + animals
            .map(a => `<option value="${a.id}">${escapeHtml(a.id_tag || a.id)} · ${escapeHtml(a.species || 'Animal')} ${escapeHtml(a.breed || '')}</option>`).join('');
    }

    async function saveProduct(event) {
        event.preventDefault();
        const id = document.getElementById('medication-id').value;
        const payload = {
            product_name: document.getElementById('medication-name').value.trim(),
            batch_number: document.getElementById('medication-batch').value.trim() || null,
            quantity: Number(document.getElementById('medication-quantity').value),
            unit: document.getElementById('medication-unit').value.trim(),
            expiry_date: document.getElementById('medication-expiry').value || null,
            supplier: document.getElementById('medication-supplier').value.trim() || null,
            low_stock_threshold: Number(document.getElementById('medication-threshold').value || 0)
        };
        try {
            await api(id ? '/api/medications/' + encodeURIComponent(id) : '/api/medications/', {
                method: id ? 'PUT' : 'POST', body: JSON.stringify(payload)
            });
            resetProductForm();
            await load();
        } catch (error) { alert(error.message); }
    }

    function editProduct(id) {
        const p = products.find(item => item.id === id);
        if (!p) return;
        document.getElementById('medication-id').value = p.id;
        document.getElementById('medication-name').value = p.product_name;
        document.getElementById('medication-batch').value = p.batch_number || '';
        document.getElementById('medication-quantity').value = p.quantity;
        document.getElementById('medication-unit').value = p.unit;
        document.getElementById('medication-expiry').value = p.expiry_date || '';
        document.getElementById('medication-supplier').value = p.supplier || '';
        document.getElementById('medication-threshold').value = p.low_stock_threshold;
        document.getElementById('medication-save').textContent = 'Update product';
        document.getElementById('medication-product-cancel').classList.remove('d-none');
        document.getElementById('medication-name').focus();
    }

    function resetProductForm() {
        document.getElementById('medication-product-form')?.reset();
        document.getElementById('medication-id').value = '';
        document.getElementById('medication-save').textContent = 'Add product';
        document.getElementById('medication-product-cancel').classList.add('d-none');
    }

    async function deleteProduct(id) {
        if (!confirm('Delete this medication product?')) return;
        try { await api('/api/medications/' + encodeURIComponent(id), { method: 'DELETE' }); await load(); }
        catch (error) { alert(error.message); }
    }

    async function recordTreatment(event) {
        event.preventDefault();
        const productId = document.getElementById('treatment-product').value;
        const payload = {
            livestock_id: document.getElementById('treatment-animal').value,
            record_date: document.getElementById('treatment-date').value,
            quantity_used: Number(document.getElementById('treatment-quantity').value),
            vet: document.getElementById('treatment-vet').value.trim() || null,
            notes: document.getElementById('treatment-notes').value.trim() || null,
            meat_withdrawal_days: Number(document.getElementById('treatment-meat-days').value),
            milk_withdrawal_days: Number(document.getElementById('treatment-milk-days').value)
        };
        try {
            const result = await api('/api/medications/' + encodeURIComponent(productId) + '/treatments', {
                method: 'POST', body: JSON.stringify(payload)
            });
            document.getElementById('treatment-result').textContent =
                'Treatment saved. Meat release: ' + result.meat_release_date + '; milk release: ' + result.milk_release_date + '. Remaining stock: ' + result.remaining_quantity + ' ' + result.unit + '.';
            event.target.reset();
            document.getElementById('treatment-date').value = new Date().toISOString().slice(0, 10);
            await load();
        } catch (error) { document.getElementById('treatment-result').textContent = error.message; }
    }

    function renderWarnings(warnings) {
        const container = document.getElementById('medication-withdrawal-warnings');
        if (!container) return;
        if (!warnings.length) {
            container.innerHTML = '<div class="alert alert-success mb-0">No animals are currently within a meat or milk withdrawal period.</div>';
            return;
        }
        container.innerHTML = '<div class="alert alert-warning"><strong>Withdrawal periods active</strong><ul class="mb-0 mt-2">' +
            warnings.map(w => {
                const animal = animals.find(a => a.id === w.livestock_id);
                return '<li>' + escapeHtml(animal?.id_tag || w.livestock_id) +
                    ' — meat release: ' + escapeHtml(w.meat_release_date) +
                    '; milk release: ' + escapeHtml(w.milk_release_date) + '</li>';
            }).join('') + '</ul>Animals with active withdrawal periods cannot be submitted for sale or marked sold.</div>';
    }

    function escapeHtml(value) {
        return String(value ?? '').replace(/[&<>"']/g, char => ({
            '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
        })[char]);
    }

    window.loadMedicationInventory = load;
})();
