function renderSales() {
    const tableBody = document.getElementById('sales-table-body');
    if (!tableBody) return;

    const animals = visibleAnimals().filter(isForSale);
    setText('sales-total', animals.length);
    const totalValue = animals.reduce((sum, a) => sum + (Number(a.price) || 0), 0);
    setText('sales-value', formatPrice(totalValue));

    tableBody.innerHTML = '';
    if (animals.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="9" class="text-center text-muted py-4">No livestock listed for sale right now.</td></tr>';
        return;
    }

    animals.forEach(animal => {
        const row = document.createElement('tr');
        const statusBadge = animal.health_status === 'Healthy'
            ? '<span class="badge bg-success">Healthy</span>'
            : `<span class="badge bg-danger">${animal.health_status || 'Not Healthy'}</span>`;
        const displayAge = calculateAgeFromDateOfBirth(animal.date_of_birth);

        row.innerHTML = `
            <td data-label="ID Tag">${animal.id_tag || animal.id}</td>
            <td data-label="Species"><strong>${animal.species}</strong></td>
            <td data-label="Breed">${animal.breed}</td>
            <td data-label="Age">${displayAge !== null ? displayAge : (animal.age ?? 'N/A')}</td>
            <td data-label="Weight">${animal.weight} kg</td>
            <td data-label="Status">${statusBadge}</td>
            <td data-label="Seller">${animal.created_by || 'N/A'}</td>
            <td data-label="Price">${formatPrice(animal.price)}</td>
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-info action-btn" data-action="view" data-id="${animal.id}" title="View">
                    <i class="bi bi-eye"></i>
                </button>
            </td>
        `;
        tableBody.appendChild(row);
    });

    tableBody.querySelectorAll('[data-action="view"]').forEach(btn =>
        btn.addEventListener('click', () => viewDetails(btn.dataset.id)));
}

/* ---------------- Health Records ---------------- */

function isVaccinated(animal) {
    const status = (animal.vaccination_status || '').toLowerCase();
    return status.includes('vaccinated') && !status.includes('not') && !status.includes('un');
}

function renderHealth() {
    const tableBody = document.getElementById('health-table-body');
    if (!tableBody) return;

    const filter = document.getElementById('health-status-filter')?.value || 'all';
    const animals = visibleAnimals().filter(animal => {
        if (filter === 'attention') return animal.health_status !== 'Healthy';
        if (filter === 'vaccinated') return isVaccinated(animal);
        if (filter === 'unvaccinated') return !isVaccinated(animal);
        return true;
    });

    tableBody.innerHTML = '';
    if (animals.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">No animals match this filter.</td></tr>';
        return;
    }

    animals.forEach(animal => {
        const row = document.createElement('tr');
        const statusBadge = animal.health_status === 'Healthy'
            ? '<span class="badge bg-success">Healthy</span>'
            : `<span class="badge bg-danger">${animal.health_status || 'Not Healthy'}</span>`;
        const vaccinationBadge = isVaccinated(animal)
            ? `<span class="badge bg-success">${animal.vaccination_status}</span>`
            : `<span class="badge bg-warning text-dark">${animal.vaccination_status || 'Unknown'}</span>`;

        row.innerHTML = `
            <td data-label="ID Tag">${animal.id_tag || animal.id}</td>
            <td data-label="Species"><strong>${animal.species}</strong></td>
            <td data-label="Breed">${animal.breed}</td>
            <td data-label="Health Status">${statusBadge}</td>
            <td data-label="Vaccination">${vaccinationBadge}</td>
            <td data-label="Location">${animal.location || 'N/A'}</td>
            <td data-label="Owner">${animal.created_by || 'N/A'}</td>
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-info action-btn" data-action="view" data-id="${animal.id}" title="View">
                    <i class="bi bi-eye"></i>
                </button>
            </td>
        `;
        tableBody.appendChild(row);
    });

    tableBody.querySelectorAll('[data-action="view"]').forEach(btn =>
        btn.addEventListener('click', () => viewDetails(btn.dataset.id)));
}

/* ---------------- Reports (ADMIN) ---------------- */

function renderReports() {
    const tableBody = document.getElementById('reports-table-body');
    if (!tableBody) return;

    const animals = cachedAnimals;
    const total = animals.length;
    const healthy = animals.filter(a => a.health_status === 'Healthy').length;
    const sick = total - healthy;
    const forSale = animals.filter(isForSale).length;
    const speciesCount = new Set(animals.map(a => a.species).filter(Boolean)).size;

    setText('report-total', total);
    setText('report-species', speciesCount);
    setText('report-healthy', healthy);
    setText('report-sick', sick);
    setText('report-for-sale', forSale);
    setText('report-healthy-sub', total ? `${Math.round((healthy / total) * 100)}% of total animals` : 'No animals yet');
    setText('report-sick-sub', total ? `${Math.round((sick / total) * 100)}% of total animals` : 'No animals yet');

    const bySpecies = {};
    animals.forEach(animal => {
        const key = animal.species || 'Other';
        if (!bySpecies[key]) {
            bySpecies[key] = { count: 0, healthy: 0, sick: 0, forSale: 0, value: 0 };
        }
        const bucket = bySpecies[key];
        bucket.count++;
        if (animal.health_status === 'Healthy') bucket.healthy++; else bucket.sick++;
        if (isForSale(animal)) {
            bucket.forSale++;
            bucket.value += Number(animal.price) || 0;
        }
    });

    tableBody.innerHTML = '';
    const speciesNames = Object.keys(bySpecies);
    if (speciesNames.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="7" class="text-center text-muted py-4">No data available yet.</td></tr>';
        return;
    }

    speciesNames.sort().forEach(species => {
        const bucket = bySpecies[species];
        const share = total ? `${Math.round((bucket.count / total) * 100)}%` : '0%';
        const row = document.createElement('tr');
        row.innerHTML = `
            <td><strong>${species}</strong></td>
            <td>${bucket.count}</td>
            <td>${share}</td>
            <td>${bucket.healthy}</td>
            <td>${bucket.sick}</td>
            <td>${bucket.forSale}</td>
            <td>${formatPrice(bucket.value)}</td>
        `;
        tableBody.appendChild(row);
    });
}

/* ---------------- Settings (ADMIN) ---------------- */

function renderSettings() {
    if (!currentUser) return;
    setText('settings-name', displayName(currentUser) || '-');
    setText('settings-email', currentUser.email || '-');
    setText('settings-role', ROLE_LABELS[currentUser.role] || currentUser.role || '-');
}

async function suggestPriceFromSettings() {
    const species = document.getElementById('settings-species')?.value || '';
    const target = document.getElementById('settings-suggestion');
    if (!target) return;
    target.textContent = 'Loading...';
    try {
        const response = await fetch(`/api/pricing/suggestions?species=${encodeURIComponent(species)}`);
        if (!response.ok) throw new Error('Could not load suggestion');
        const suggestion = await response.json();
        if (suggestion.suggested_price !== null && suggestion.suggested_price !== undefined) {
            target.textContent = `Suggested ${species} price: R ${Number(suggestion.suggested_price).toLocaleString()} (based on ${suggestion.sample_size} listing(s))`;
        } else {
            target.textContent = 'No price data available yet.';
        }
    } catch (error) {
        target.textContent = 'Could not load a price suggestion right now.';
    }
}

/* ---------------- Purchases (BUYER) ---------------- */

async function renderPurchases() {
    await loadMyPurchases();
    updatePurchasePriceHint('purchases-price-cattle', 'Cattle');
    updatePurchasePriceHint('purchases-price-sheep', 'Sheep');
}

async function loadMyPurchases() {
    if (!currentUser) return;
    try {
        const response = await fetch('/api/purchases/mine');
        if (!response.ok) {
            cachedMyPurchases = [];
            const tableBody = document.getElementById('purchases-table-body');
            if (tableBody) {
                tableBody.innerHTML = `<tr><td colspan="6" class="text-center text-muted py-4">
                    Could not load your purchase requests. Please try again.
                    <button class="btn btn-sm btn-outline-secondary ms-2" data-action="retry-my-purchases"><i class="bi bi-arrow-clockwise"></i> Retry</button>
                </td></tr>`;
                tableBody.querySelectorAll('[data-action="retry-my-purchases"]').forEach(btn =>
                    btn.addEventListener('click', loadMyPurchases));
            }
            return;
        }
        cachedMyPurchases = await response.json();
    } catch (error) {
        console.error('Error loading my purchases:', error);
        return;
    }
    renderMyPurchases();
}

function purchaseStatusBadge(status) {
    switch ((status || '').toUpperCase()) {
        case 'PENDING':
            return '<span class="badge bg-warning text-dark"><i class="bi bi-hourglass-split"></i> Waiting for approval</span>';
        case 'APPROVED':
            return '<span class="badge bg-success"><i class="bi bi-check-circle"></i> Approved</span>';
        case 'DECLINED':
            return '<span class="badge bg-danger"><i class="bi bi-x-circle"></i> Declined</span>';
        default:
            return `<span class="badge bg-secondary">${status || 'Unknown'}</span>`;
    }
}

function renderMyPurchases() {
    const tableBody = document.getElementById('purchases-table-body');
    if (!tableBody) return;

    tableBody.innerHTML = '';
    if (cachedMyPurchases.length === 0) {
        tableBody.innerHTML = `<tr><td colspan="6" class="text-center text-muted py-4">
            You have not requested to buy any livestock yet.
            <button class="btn btn-sm btn-success ms-2" data-goto-view="marketplace"><i class="bi bi-shop"></i> Browse Marketplace</button>
        </td></tr>`;
        tableBody.querySelectorAll('[data-goto-view]').forEach(item =>
            item.addEventListener('click', () => switchView(item.dataset.gotoView)));
        return;
    }

    cachedMyPurchases.forEach(request => {
        const row = document.createElement('tr');
        const requested = request.created_at ? new Date(request.created_at).toLocaleString() : '-';
        const cancelBtn = (request.status || '').toUpperCase() === 'PENDING'
            ? `<button class="btn btn-sm btn-outline-danger action-btn" data-action="cancel-request" data-id="${request.id}" title="Cancel request">
                    <i class="bi bi-x-lg"></i> Cancel
               </button>`
            : '';
        row.innerHTML = `
            <td data-label="Animal"><strong>${request.animal_summary || request.livestock_id}</strong></td>
            <td data-label="Seller">${request.seller_name || request.seller_email || 'N/A'}</td>
            <td data-label="Offer Price">${formatPrice(request.price)}</td>
            <td data-label="Status">${purchaseStatusBadge(request.status)}</td>
            <td data-label="Requested">${requested}</td>
            <td data-label="Actions" class="table-actions actions-cell">${cancelBtn}</td>
        `;
        tableBody.appendChild(row);
    });

    tableBody.querySelectorAll('[data-action="cancel-request"]').forEach(btn =>
        btn.addEventListener('click', () => cancelPurchaseRequest(btn.dataset.id)));
}

async function cancelPurchaseRequest(id) {
    if (!window.confirm('Cancel this purchase request?')) return;
    try {
        const response = await fetch(`/api/purchases/${id}/cancel`, { method: 'PUT' });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(result.error || 'Failed to cancel the purchase request');
        }
        showAlert(result.message || 'Purchase request cancelled', 'success');
        await loadMyPurchases();
        await loadMarketplace();
        closePage();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

function updatePurchasePriceHint(elementId, species) {
    const el = document.getElementById(elementId);
    if (!el) return;
    const priced = cachedMarketplace.filter(a => a.species === species && a.price !== null && a.price !== undefined);
    if (priced.length === 0) {
        el.textContent = 'No listings';
        return;
    }
    const avg = priced.reduce((sum, a) => sum + Number(a.price), 0) / priced.length;
    el.textContent = `avg ${formatPrice(Math.round(avg * 100) / 100)}`;
}

/* ---------------- Users (ADMIN) ---------------- */

async function loadUsers() {
    if (!currentUser || currentUser.role !== 'ADMIN') return;

    try {
        const response = await fetch('/api/auth/users');
        if (!response.ok) return;

        const users = await response.json();
        const tbody = document.getElementById('users-table-body');
        tbody.innerHTML = '';

        users.forEach(user => {
            const row = document.createElement('tr');
            const loginDate = user.last_login ? new Date(user.last_login).toLocaleString() : 'Never';
            const role = (user.role || 'USER').toUpperCase();
            row.innerHTML = `
                <td data-label="Name">${user.name || '-'}</td>
                <td data-label="Email">${user.email}</td>
                <td data-label="Role">
                    <select class="form-select form-select-sm" id="role-${user.id}">
                        <option value="USER" ${role === 'USER' ? 'selected' : ''}>USER</option>
                        <option value="ADMIN" ${role === 'ADMIN' ? 'selected' : ''}>ADMIN</option>
                        <option value="BUYER" ${role === 'BUYER' ? 'selected' : ''}>BUYER</option>
                    </select>
                </td>
                <td data-label="Last Login">${loginDate}</td>
                <td data-label="Action" class="actions-cell">
                    <button class="btn btn-sm btn-outline-primary" data-action="save-role" data-email="${encodeURIComponent(user.email)}" data-id="${user.id}">Save</button>
                </td>
            `;
            tbody.appendChild(row);
        });

        tbody.querySelectorAll('[data-action="save-role"]').forEach(btn =>
            btn.addEventListener('click', () => updateUserRole(btn.dataset.email, btn.dataset.id)));
    } catch (error) {
        console.error('Error loading users:', error);
    }
}

async function updateUserRole(encodedEmail, id) {
    const email = decodeURIComponent(encodedEmail);
    const role = document.getElementById(`role-${id}`).value;
    try {
        const response = await fetch(`/api/auth/users/${encodeURIComponent(email)}`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ role })
        });

        if (!response.ok) {
            const error = await response.json();
            throw new Error(error.error || 'Failed to update role');
        }

        showAlert(`Role updated for ${email}`, 'success');
        loadUsers();
        closePage();
    } catch (error) {
        showAlert('Error updating role: ' + error.message, 'danger');
    }
}

/* ---------------- Helpers ---------------- */

