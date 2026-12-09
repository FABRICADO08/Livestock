(() => {
    'use strict';

    let transactions = [];
    let farmOptions = [];
    let animals = [];
    let firebaseFinanceActive = false;

    async function getFirebaseFinanceRepository() {
        if (currentUser?.role !== 'USER' || typeof getFirebaseAnimalRepository !== 'function') return null;
        const animalRepository = await getFirebaseAnimalRepository();
        if (!animalRepository) return null;
        return import("./firebase-finance-repository.js");
    }

    document.addEventListener('DOMContentLoaded', () => {
        if (typeof VIEW_TITLES !== 'undefined') {
            VIEW_TITLES.finance = ['Farm Finances', 'Track income, expenses and farm transactions'];
        }
        document.querySelectorAll('[data-view="finance"]').forEach(link => {
            link.addEventListener('click', loadFinance);
        });
        document.getElementById('finance-apply')?.addEventListener('click', loadFinance);
        document.getElementById('finance-form')?.addEventListener('submit', saveTransaction);
        document.getElementById('finance-cancel')?.addEventListener('click', resetForm);
        document.getElementById('finance-filter-farm')?.addEventListener('change', loadFinance);
        document.getElementById('finance-form-farm')?.addEventListener('change', updateAnimalOptions);
        const today = new Date();
        const start = new Date(today.getFullYear(), today.getMonth() - 6, today.getDate());
        setValue('finance-from', toDateInput(start));
        setValue('finance-to', toDateInput(today));
        setValue('finance-date', toDateInput(today));
        if (currentUser?.role !== 'ADMIN') {
            hide('finance-filter-farm-wrap');
            hide('finance-form-farm-wrap');
        }
        loadFinance();
    });

    async function api(url, options = {}) {
        const response = await fetch(url, {
            credentials: 'same-origin',
            ...options,
            headers: { 'Content-Type': 'application/json', ...(options.headers || {}) }
        });
        const body = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(body.message || body.error || 'Finance request failed');
        return body;
    }

    async function loadFinance() {
        const status = document.getElementById('finance-status');
        if (!status) return;
        status.textContent = 'Loading transactions…';
        status.className = 'small text-muted';
        const isAdmin = currentUser?.role === 'ADMIN';
        const filterFarmWrap = document.getElementById('finance-filter-farm-wrap');
        const formFarmWrap = document.getElementById('finance-form-farm-wrap');
        if (filterFarmWrap) filterFarmWrap.style.display = isAdmin ? '' : 'none';
        if (formFarmWrap) formFarmWrap.style.display = isAdmin ? '' : 'none';
        const formFarm = document.getElementById('finance-form-farm');
        if (formFarm) formFarm.required = isAdmin;
        try {
            const params = new URLSearchParams();
            const from = value('finance-from');
            const to = value('finance-to');
            const type = value('finance-filter-type');
            const category = value('finance-filter-category');
            if (from) params.set('from', from);
            if (to) params.set('to', to);
            if (type) params.set('type', type);
            if (category) params.set('category', category);
            if (currentUser?.role === 'ADMIN') params.set('farm_owner', value('finance-filter-farm') || 'ALL');
            const firebaseRepository = await getFirebaseFinanceRepository();
            firebaseFinanceActive = !!firebaseRepository;
            const result = firebaseRepository
                ? await firebaseRepository.listMyFinanceTransactions({
                    from, to, type, category
                })
                : await api('/api/finance/transactions?' + params.toString());
            transactions = result.transactions || [];
            farmOptions = result.farm_options || [];
            populateFarmOptions();
            populateCategories(result.categories || []);
            await loadAnimals();
            renderTotals(result.totals_by_currency || {});
            renderTransactions();
            setText('finance-count', `${result.transaction_count || 0} transaction(s)`);
            status.textContent = `Showing ${transactions.length} transaction(s)`;
        } catch (error) {
            status.textContent = error.message || 'Could not load farm finances';
            status.className = 'small text-danger';
            setText('finance-table-body', '');
            const body = document.getElementById('finance-table-body');
            if (body) body.innerHTML = '<tr><td colspan="8" class="text-center text-danger py-4">Transactions could not be loaded.</td></tr>';
            setText('finance-totals', '');
        }
    }

    function populateFarmOptions() {
        if (currentUser?.role !== 'ADMIN') return;
        ['finance-filter-farm', 'finance-form-farm'].forEach(id => {
            const select = document.getElementById(id);
            if (!select) return;
            const selected = select.value;
            const isFilter = id === 'finance-filter-farm';
            select.innerHTML = isFilter ? '<option value="ALL">All farms</option>' : '<option value="">Select farm</option>';
            farmOptions.forEach(farm => {
                const option = document.createElement('option');
                option.value = farm.email;
                option.textContent = farm.name || farm.email;
                select.appendChild(option);
            });
            if (farmOptions.some(farm => farm.email === selected)) select.value = selected;
            else if (!isFilter && farmOptions.length) select.value = farmOptions[0].email;
        });
    }

    function populateCategories(categories) {
        const select = document.getElementById('finance-filter-category');
        if (!select) return;
        const selected = select.value;
        select.innerHTML = '<option value="">All categories</option>';
        categories.forEach(category => {
            const option = document.createElement('option');
            option.value = category;
            option.textContent = category;
            select.appendChild(option);
        });
        select.value = categories.includes(selected) ? selected : '';
    }

    async function loadAnimals() {
        try {
            const firebaseRepository = firebaseFinanceActive && typeof getFirebaseAnimalRepository === 'function'
                ? await getFirebaseAnimalRepository() : null;
            if (firebaseRepository) {
                const owned = await firebaseRepository.listMyAnimals();
                animals = owned.map(animal => ({
                    ...animal,
                    id_tag: animal.idTag || animal.id,
                    created_by_email: currentUser?.email || '',
                    species: animal.species,
                    breed: animal.breed
                }));
            } else {
                animals = await api('/api/livestock/?status=ALL');
            }
            updateAnimalOptions();
        } catch (_) {
            animals = [];
            updateAnimalOptions();
        }
    }

    function updateAnimalOptions() {
        const select = document.getElementById('finance-animal');
        if (!select) return;
        const selected = select.value;
        const owner = currentUser?.role === 'ADMIN' ? value('finance-form-farm') : currentUser?.email;
        const available = animals.filter(animal => {
            const animalOwner = animal.created_by_email || animal.createdByEmail || animal.created_by || '';
            return !owner || animalOwner.toLowerCase() === owner.toLowerCase();
        });
        select.innerHTML = '<option value="">No animal reference</option>';
        available.forEach(animal => {
            const option = document.createElement('option');
            option.value = animal.id;
            option.textContent = `${animal.id_tag || animal.id} · ${animal.species || 'Animal'} ${animal.breed || ''}`;
            select.appendChild(option);
        });
        if (available.some(animal => animal.id === selected)) select.value = selected;
    }

    function renderTotals(totals) {
        const container = document.getElementById('finance-totals');
        if (!container) return;
        container.innerHTML = '';
        const currencies = Object.entries(totals);
        if (!currencies.length) {
            container.innerHTML = '<div class="col-12"><div class="alert alert-light mb-0">No transactions in the selected filters.</div></div>';
            return;
        }
        currencies.forEach(([currency, values]) => {
            const col = document.createElement('div');
            col.className = 'col-12 col-md-4';
            const card = document.createElement('div');
            card.className = 'panel-card h-100';
            const body = document.createElement('div');
            body.className = 'panel-body';
            const title = document.createElement('div');
            title.className = 'small text-muted mb-2';
            title.textContent = `Totals · ${currency}`;
            const income = totalLine('Income', values.income, currency, 'text-success');
            const expense = totalLine('Expenses', values.expenses, currency, 'text-danger');
            const net = totalLine('Net', values.net, currency, 'fw-bold');
            body.append(title, income, expense, net);
            card.appendChild(body);
            col.appendChild(card);
            container.appendChild(col);
        });
    }

    function totalLine(label, amount, currency, className) {
        const row = document.createElement('div');
        row.className = 'd-flex justify-content-between gap-2 py-1';
        const name = document.createElement('span');
        name.textContent = label;
        const value = document.createElement('span');
        value.className = className;
        value.textContent = formatMoney(amount, currency);
        row.append(name, value);
        return row;
    }

    function renderTransactions() {
        const body = document.getElementById('finance-table-body');
        if (!body) return;
        body.innerHTML = '';
        if (!transactions.length) {
            body.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">No transactions found. Add your first income or expense above.</td></tr>';
            return;
        }
        transactions.forEach(transaction => {
            const row = document.createElement('tr');
            addCell(row, transaction.transaction_date);
            const typeCell = document.createElement('td');
            const badge = document.createElement('span');
            badge.className = transaction.type === 'INCOME' ? 'badge bg-success' : 'badge bg-danger';
            badge.textContent = transaction.type;
            typeCell.appendChild(badge);
            row.appendChild(typeCell);
            addCell(row, transaction.category);
            addCell(row, transaction.description || '—');
            addCell(row, transaction.supplier || '—');
            addCell(row, transaction.livestock_id || '—');
            const amount = document.createElement('td');
            amount.className = 'text-end fw-semibold';
            amount.textContent = formatMoney(transaction.amount, transaction.currency);
            row.appendChild(amount);
            const actions = document.createElement('td');
            if (!transaction.livestock_id) {
                const allocate = document.createElement('button');
                allocate.className = 'btn btn-sm btn-outline-success me-1';
                allocate.textContent = 'Allocate';
                allocate.addEventListener('click', () => openTransactionAllocation(transaction));
                actions.appendChild(allocate);
            }
            const edit = document.createElement('button');
            edit.className = 'btn btn-sm btn-outline-primary me-1';
            edit.textContent = 'Edit';
            edit.addEventListener('click', () => editTransaction(transaction.id));
            const remove = document.createElement('button');
            remove.className = 'btn btn-sm btn-outline-danger';
            remove.textContent = 'Delete';
            remove.addEventListener('click', () => deleteTransaction(transaction.id));
            actions.append(edit, remove);
            row.appendChild(actions);
            body.appendChild(row);
        });
    }

    async function saveTransaction(event) {
        event.preventDefault();
        const id = value('finance-id');
        const payload = {
            type: value('finance-type'),
            transaction_date: value('finance-date'),
            amount: value('finance-amount'),
            currency: value('finance-currency').trim().toUpperCase() || 'ZAR',
            category: value('finance-category').trim(),
            description: value('finance-description').trim() || null,
            payment_method: value('finance-payment-method').trim() || null,
            livestock_id: value('finance-animal') || null,
            supplier: value('finance-supplier').trim() || null
        };
        if (currentUser?.role === 'ADMIN') payload.farm_owner = value('finance-form-farm') || null;
        try {
            const firebaseRepository = await getFirebaseFinanceRepository();
            if (firebaseRepository) {
                if (id) await firebaseRepository.updateMyFinanceTransaction(id, payload);
                else await firebaseRepository.createMyFinanceTransaction(payload);
            } else {
                await api(id ? '/api/finance/transactions/' + encodeURIComponent(id) : '/api/finance/transactions', {
                    method: id ? 'PUT' : 'POST',
                    body: JSON.stringify(payload)
                });
            }
            resetForm();
            await loadFinance();
        } catch (error) {
            alert(error.message || 'Could not save transaction');
        }
    }

    function editTransaction(id) {
        const item = transactions.find(transaction => transaction.id === id);
        if (!item) return;
        setValue('finance-id', item.id);
        setValue('finance-type', item.type);
        setValue('finance-date', item.transaction_date);
        setValue('finance-amount', item.amount);
        setValue('finance-currency', item.currency);
        setValue('finance-category', item.category);
        setValue('finance-description', item.description || '');
        setValue('finance-payment-method', item.payment_method || '');
        setValue('finance-supplier', item.supplier || '');
        if (currentUser?.role === 'ADMIN') setValue('finance-form-farm', item.owner_email);
        updateAnimalOptions();
        setValue('finance-animal', item.livestock_id || '');
        setText('finance-form-heading', 'Edit transaction');
        setText('finance-save', 'Update transaction');
        show('finance-cancel');
        document.getElementById('finance-type')?.focus();
    }

    async function deleteTransaction(id) {
        if (!confirm('Delete this transaction?')) return;
        try {
            const firebaseRepository = await getFirebaseFinanceRepository();
            if (firebaseRepository) await firebaseRepository.deleteMyFinanceTransaction(id);
            else await api('/api/finance/transactions/' + encodeURIComponent(id), { method: 'DELETE' });
            await loadFinance();
        } catch (error) {
            alert(error.message || 'Could not delete transaction');
        }
    }

    function resetForm() {
        document.getElementById('finance-form')?.reset();
        setValue('finance-id', '');
        setValue('finance-currency', 'ZAR');
        setValue('finance-date', toDateInput(new Date()));
        setText('finance-form-heading', 'Add transaction');
        setText('finance-save', 'Save transaction');
        hide('finance-cancel');
        updateAnimalOptions();
    }

    function addCell(row, value) {
        const cell = document.createElement('td');
        cell.textContent = value ?? '—';
        row.appendChild(cell);
    }

    function formatMoney(amount, currency) {
        const value = Number(amount || 0);
        try {
            return new Intl.NumberFormat(undefined, { style: 'currency', currency }).format(value);
        } catch (_) {
            return `${currency} ${value.toFixed(2)}`;
        }
    }

    function value(id) { return document.getElementById(id)?.value ?? ''; }
    function setValue(id, value) { const element = document.getElementById(id); if (element) element.value = value ?? ''; }
    function setText(id, value) { const element = document.getElementById(id); if (element) element.textContent = value ?? ''; }
    function hide(id) { const element = document.getElementById(id); if (element) element.classList.add('d-none'); }
    function show(id) { const element = document.getElementById(id); if (element) element.classList.remove('d-none'); }
    function toDateInput(date) {
        return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`;
    }

    async function openTransactionAllocation(transaction) {
    try {
        const firebaseRepository = await getFirebaseFinanceRepository();
        const result = firebaseRepository
            ? { allocations: await firebaseRepository.listMyFinanceAllocations(transaction.id) }
            : await api('/api/finance/transactions/' + encodeURIComponent(transaction.id) + '/allocations');
        const existing = result.allocations || [];
        const owner = transaction.owner_email;
        const eligibleAnimals = animals.filter(animal => {
            const animalOwner = animal.created_by_email || animal.createdByEmail || animal.created_by || '';
            return !owner || animalOwner.toLowerCase() === owner.toLowerCase();
        });
        const modalId = 'transactionAllocationModal';
        document.getElementById(modalId)?.remove();
        const modalElement = document.createElement('div');
        modalElement.className = 'modal fade';
        modalElement.id = modalId;
        modalElement.tabIndex = -1;
        modalElement.innerHTML = `
            <div class="modal-dialog modal-lg"><div class="modal-content">
                <div class="modal-header"><h5 class="modal-title">Allocate ${formatMoney(transaction.amount, transaction.currency)} to animals</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
                <form id="transaction-allocation-form">
                    <div class="modal-body">
                        <p class="small text-muted">Split this transaction across one or more animals. Allocated amounts cannot exceed the original transaction. Any remainder stays at farm level.</p>
                        <div id="allocation-rows"></div>
                        <button type="button" id="allocation-add-row" class="btn btn-sm btn-outline-secondary mt-2">Add animal</button>
                        <div id="allocation-total" class="fw-semibold mt-3">Allocated: 0.00</div>
                        <div id="allocation-error" class="text-danger small mt-2"></div>
                    </div>
                    <div class="modal-footer"><button type="button" class="btn btn-outline-secondary" data-bs-dismiss="modal">Cancel</button><button type="submit" class="btn btn-primary">Save allocations</button></div>
                </form>
            </div></div>`;
        document.body.appendChild(modalElement);
        const rows = modalElement.querySelector('#allocation-rows');
        const addRow = (animalId = '', amount = '') => {
            const row = document.createElement('div');
            row.className = 'row g-2 align-items-end mb-2 allocation-row';
            const animalCol = document.createElement('div');
            animalCol.className = 'col-7';
            const select = document.createElement('select');
            select.className = 'form-select allocation-animal';
            select.innerHTML = '<option value="">Select animal</option>';
            eligibleAnimals.forEach(animal => {
                const option = document.createElement('option');
                option.value = animal.id;
                option.textContent = `${animal.id_tag || animal.id} · ${animal.species || 'Animal'} ${animal.breed || ''}`;
                select.appendChild(option);
            });
            select.value = animalId;
            animalCol.appendChild(select);
            const amountCol = document.createElement('div');
            amountCol.className = 'col-4';
            const amountInput = document.createElement('input');
            amountInput.type = 'number';
            amountInput.min = '0.01';
            amountInput.step = '0.01';
            amountInput.className = 'form-control allocation-amount';
            amountInput.placeholder = 'Amount';
            amountInput.value = amount;
            amountCol.appendChild(amountInput);
            const removeCol = document.createElement('div');
            removeCol.className = 'col-1';
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'btn btn-sm btn-outline-danger';
            remove.textContent = '×';
            remove.addEventListener('click', () => { row.remove(); updateTotal(); });
            removeCol.appendChild(remove);
            row.append(animalCol, amountCol, removeCol);
            rows.appendChild(row);
            select.addEventListener('change', updateTotal);
            amountInput.addEventListener('input', updateTotal);
            updateTotal();
        };
        const updateTotal = () => {
            const values = [...rows.querySelectorAll('.allocation-amount')].map(input => Number(input.value || 0));
            const total = values.reduce((sum, value) => sum + value, 0);
            const transactionAmount = Number(transaction.amount || 0);
            const unallocated = Math.max(0, transactionAmount - total);
            modalElement.querySelector('#allocation-total').textContent =
                `Allocated: ${formatMoney(total, transaction.currency)} · Unallocated: ${formatMoney(unallocated, transaction.currency)}`;
        };
        if (existing.length) existing.forEach(item => addRow(item.livestock_id, item.amount));
        else addRow();
        modalElement.querySelector('#allocation-add-row').addEventListener('click', () => addRow());
        modalElement.querySelector('#transaction-allocation-form').addEventListener('submit', async event => {
            event.preventDefault();
            const allocationRows = [...rows.querySelectorAll('.allocation-row')];
            const payload = allocationRows.map(row => ({
                livestock_id: row.querySelector('.allocation-animal').value,
                amount: row.querySelector('.allocation-amount').value
            })).filter(item => item.livestock_id && item.amount);
            try {
                const repository = await getFirebaseFinanceRepository();
                if (repository) await repository.replaceMyFinanceAllocations(transaction.id, payload.allocations);
                else await api('/api/finance/transactions/' + encodeURIComponent(transaction.id) + '/allocations', {
                    method: 'PUT',
                    body: JSON.stringify({ allocations: payload })
                });
                bootstrap.Modal.getInstance(modalElement)?.hide();
                await loadFinance();
            } catch (error) {
                modalElement.querySelector('#allocation-error').textContent = error.message || 'Could not save allocations';
            }
        });
        new bootstrap.Modal(modalElement).show();
    } catch (error) {
        alert(error.message || 'Could not load transaction allocations');
    }
}

})();
