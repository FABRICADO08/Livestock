async function loadLivestock() {
    if (!currentUser || currentUser.role === 'BUYER') return;

    try {
        const searchTerm = document.getElementById('search-input')?.value || '';
        const filter = document.getElementById('health-filter')?.value || '';
        const species = document.getElementById('species-filter')?.value || '';
        const breed = document.getElementById('breed-filter')?.value || '';
        const gender = document.getElementById('gender-filter')?.value || '';
        const status = document.getElementById('lifecycle-status-filter')?.value || '';

        let url = `/api/livestock/?page=${currentPage}&limit=${pageSize}`;
        if (searchTerm) url += `&q=${encodeURIComponent(searchTerm)}`;
        if (filter) url += `&filter=${encodeURIComponent(filter)}`;
        if (species) url += `&species=${encodeURIComponent(species)}`;
        if (breed) url += `&breed=${encodeURIComponent(breed)}`;
        if (gender) url += `&gender=${encodeURIComponent(gender)}`;
        if (status) url += `&status=${encodeURIComponent(status)}`;

        const response = await fetch(url);
        if (!response.ok) {
            const error = await response.json();
            showAlert('Error loading records: ' + (error.error || 'Unknown error'), 'danger');
            return;
        }

        cachedAnimals = await response.json();
        if (currentView === 'animals') {
            displayLivestock(currentUser.role === 'ADMIN' ? cachedAnimals : cachedAnimals.filter(isOwnAnimal));
        }
        if (currentView === 'sales') renderSales();
        if (currentView === 'health') renderHealth();
        if (currentView === 'reports') renderReports();
        renderDashboard();
    } catch (error) {
        showAlert('Network error: ' + error.message, 'danger');
    }
}

function isOwnAnimal(animal) {
    if (!currentUser) return false;
    const ownerEmail = animal.created_by_email || '';
    if (ownerEmail && ownerEmail.toLowerCase() === currentUser.email.toLowerCase()) return true;
    const createdBy = (animal.created_by || '').toLowerCase();
    return createdBy === currentUser.email.toLowerCase()
        || (currentUser.name && createdBy === currentUser.name.toLowerCase());
}

function animalStatus(animal) {
    return (animal.status || 'ACTIVE').toUpperCase();
}

function statusBadgeHtml(animal) {
    const status = animalStatus(animal);
    if (status === 'SOLD') return '<span class="badge bg-info text-dark">Sold</span>';
    if (status === 'DEAD') return '<span class="badge bg-dark">Dead</span>';
    return '<span class="badge bg-secondary">Active</span>';
}

function canModifyAnimal(animal) {
    if (!currentUser || currentUser.role === 'BUYER') return false;
    if (currentUser.role === 'ADMIN') return true;
    return isOwnAnimal(animal);
}

function displayLivestock(animals) {
    const tableBody = document.getElementById('livestock-table-body');
    tableBody.innerHTML = '';

    if (animals.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="12" class="text-center text-muted py-4">No records found. Add your first livestock!</td></tr>';
        return;
    }

    animals.forEach(animal => {
        const row = document.createElement('tr');
        const statusBadge = statusBadgeHtml(animal);
        const displayAge = calculateAgeFromDateOfBirth(animal.date_of_birth);
        const canModify = canModifyAnimal(animal);
        const createdAt = animal.created_at || animal.date;
        const isActive = animalStatus(animal) === 'ACTIVE';

        row.innerHTML = `
            <td data-label="ID Tag">${animal.id_tag || animal.id}</td>
            <td data-label="Species"><strong>${animal.species}</strong></td>
            <td data-label="Breed">${animal.breed}</td>
            <td data-label="Age">${displayAge !== null ? displayAge : (animal.age ?? 'N/A')}</td>
            <td data-label="Weight">${animal.weight} kg</td>
            <td data-label="Status">${statusBadge}</td>
            <td data-label="Gender">${animal.gender}</td>
            <td data-label="Type">${animal.classification}</td>
            <td data-label="Price">${formatPrice(animal.price)}</td>
            <td data-label="Owner">${animal.created_by || 'N/A'}</td>
            <td data-label="Created At">${createdAt ? new Date(createdAt).toLocaleDateString() : 'N/A'}</td>
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-info action-btn" data-action="view" data-id="${animal.id}" title="View">
                    <i class="bi bi-eye"></i>
                </button>
                <button class="btn btn-sm btn-warning action-btn" data-action="edit" data-id="${animal.id}" title="Edit" ${canModify ? '' : 'disabled'}>
                    <i class="bi bi-pencil"></i>
                </button>
                <button class="btn btn-sm btn-dark action-btn" data-action="dead" data-id="${animal.id}" title="Mark as Dead" ${canModify && isActive ? '' : 'disabled'}>
                    <i class="bi bi-heartbreak"></i>
                </button>
                <button class="btn btn-sm btn-danger action-btn" data-action="delete" data-id="${animal.id}" title="Delete" ${canModify ? '' : 'disabled'}>
                    <i class="bi bi-trash"></i>
                </button>
            </td>
        `;
        tableBody.appendChild(row);
    });

    bindRowActions(tableBody, {
        view: viewDetails,
        edit: editAnimal,
        dead: markAnimalDead,
        delete: deleteAnimal
    });
}

/* ---------------- Sold / Dead (separated lists) ---------------- */

async function loadByStatus(status) {
    if (!currentUser || currentUser.role === 'BUYER') return [];
    try {
        const response = await fetch(`/api/livestock/?status=${status}&page=0&limit=${pageSize}`);
        if (!response.ok) return [];
        return await response.json();
    } catch (error) {
        return [];
    }
}

async function loadAllByStatus(status) {
    if (!currentUser || currentUser.role === 'BUYER') return [];
    const animals = [];
    for (let page = 0; ; page++) {
        const response = await fetch(`/api/livestock/?status=${encodeURIComponent(status)}&page=${page}&limit=${pageSize}`);
        if (!response.ok) throw new Error('Could not load all animal records');
        const currentPageAnimals = await response.json();
        animals.push(...currentPageAnimals);
        if (currentPageAnimals.length < pageSize) return animals;
    }
}

async function loadSoldAnimals() {
    cachedSoldAnimals = await loadByStatus('SOLD');
    renderStatusList('sold-table-body', visibleStatusAnimals(cachedSoldAnimals), true);
}

async function loadDeadAnimals() {
    cachedDeadAnimals = await loadByStatus('DEAD');
    renderStatusList('dead-table-body', visibleStatusAnimals(cachedDeadAnimals), false);
}

function visibleStatusAnimals(list) {
    if (!currentUser) return [];
    if (currentUser.role === 'ADMIN') return list;
    return list.filter(isOwnAnimal);
}

function renderStatusList(tbodyId, animals, showPrice) {
    const tableBody = document.getElementById(tbodyId);
    if (!tableBody) return;
    const colspan = showPrice ? 9 : 8;
    tableBody.innerHTML = '';
    if (animals.length === 0) {
        tableBody.innerHTML = `<tr><td colspan="${colspan}" class="text-center text-muted py-4">No animals in this list.</td></tr>`;
        return;
    }

    animals.forEach(animal => {
        const row = document.createElement('tr');
        const displayAge = calculateAgeFromDateOfBirth(animal.date_of_birth);
        const canModify = canModifyAnimal(animal);
        row.innerHTML = `
            <td data-label="ID Tag">${animal.id_tag || animal.id}</td>
            <td data-label="Species"><strong>${animal.species}</strong></td>
            <td data-label="Breed">${animal.breed}</td>
            <td data-label="Age">${displayAge !== null ? displayAge : (animal.age ?? 'N/A')}</td>
            <td data-label="Weight">${animal.weight} kg</td>
            <td data-label="Status">${statusBadgeHtml(animal)}</td>
            <td data-label="${showPrice ? 'Seller' : 'Owner'}">${animal.created_by || 'N/A'}</td>
            ${showPrice ? `<td data-label="Price">${formatPrice(animal.price)}</td>` : ''}
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-info action-btn" data-action="view" data-id="${animal.id}" title="View">
                    <i class="bi bi-eye"></i>
                </button>
                <button class="btn btn-sm btn-warning action-btn" data-action="edit" data-id="${animal.id}" title="Edit" ${canModify ? '' : 'disabled'}>
                    <i class="bi bi-pencil"></i>
                </button>
            </td>
        `;
        tableBody.appendChild(row);
    });

    bindRowActions(tableBody, { view: viewDetails, edit: editAnimal });
}

async function editAnimal(id) {
    window.location.href = `/add-livestock.html?id=${encodeURIComponent(id)}`;
}

async function deleteAnimal(id) {
    let animal = cachedAnimals.find(a => String(a.id) === String(id));
    if (!animal) {
        showAlert('Animal not found', 'danger');
        return;
    }
    if (!canModifyAnimal(animal)) {
        showAlert('You can only delete your own records', 'warning');
        return;
    }
    if (!confirm('Are you sure you want to delete this record?')) return;

    try {
        const response = await fetch(`/api/livestock/${id}`, { method: 'DELETE' });
        if (!response.ok) {
            const error = await response.json();
            throw new Error(error.error || 'Delete failed');
        }
        showAlert('Record deleted successfully!', 'success');
        await loadLivestock();
    } catch (error) {
        showAlert('Error deleting record: ' + error.message, 'danger');
    }
}

async function markAnimalDead(id) {
    const animal = cachedAnimals.find(a => String(a.id) === String(id));
    if (!animal) {
        showAlert('Animal not found', 'danger');
        return;
    }
    if (!canModifyAnimal(animal)) {
        showAlert('You can only update your own records', 'warning');
        return;
    }
    if (!confirm(`Mark ${animal.species} (${animal.id_tag || id}) as dead? It will be moved to the Dead list.`)) return;

    try {
        const response = await fetch(`/api/livestock/${id}/status`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ status: 'DEAD' })
        });
        if (!response.ok) {
            const error = await response.json();
            throw new Error(error.error || 'Could not mark animal as dead');
        }
        showAlert('Animal marked as dead.', 'success');
        await loadLivestock();
    } catch (error) {
        showAlert('Error updating status: ' + error.message, 'danger');
    }
}


async function loadArchivedAnimals() {
    const response = await fetch('/api/livestock/?status=ALL&include_archived=true&page=0&limit=1000');
    if (!response.ok) throw new Error('Could not load archived animals');
    const all = await response.json();
    cachedArchivedAnimals = visibleStatusAnimals(all.filter(animal => animal.archived === true));
    renderArchivedAnimals();
}

function renderArchivedAnimals() {
    const tableBody = document.getElementById('archived-table-body');
    if (!tableBody) return;
    tableBody.innerHTML = '';
    if (cachedArchivedAnimals.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">No archived animal records.</td></tr>';
        return;
    }
    cachedArchivedAnimals.forEach(animal => {
        const row = document.createElement('tr');
        const age = calculateAgeFromDateOfBirth(animal.date_of_birth);
        row.innerHTML = `
            <td data-label="ID Tag">${escapeProfileText(animal.id_tag || animal.id)}</td>
            <td data-label="Species"><strong>${escapeProfileText(animal.species || '—')}</strong></td>
            <td data-label="Breed">${escapeProfileText(animal.breed || '—')}</td>
            <td data-label="Age">${age !== null ? age : (animal.age ?? 'N/A')}</td>
            <td data-label="Weight">${animal.weight ?? 'N/A'} kg</td>
            <td data-label="Status"><span class="badge bg-secondary">Archived</span></td>
            <td data-label="Owner">${escapeProfileText(animal.created_by || 'N/A')}</td>
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-info action-btn" data-action="view" data-id="${animal.id}" title="View"><i class="bi bi-eye"></i></button>
                <button class="btn btn-sm btn-success action-btn" data-action="restore" data-id="${animal.id}" title="Restore"><i class="bi bi-arrow-counterclockwise"></i></button>
            </td>`;
        tableBody.appendChild(row);
    });
    bindRowActions(tableBody, { view: viewDetails, restore: restoreAnimal });
}

async function archiveAnimal(id) {
    const animal = [...cachedAnimals, ...cachedSoldAnimals, ...cachedDeadAnimals].find(item => String(item.id) === String(id));
    if (!animal || !canModifyAnimal(animal)) {
        showAlert('You can only archive your own animal records.', 'warning');
        return;
    }
    if (!confirm(`Archive ${animal.species || 'this animal'} (${animal.id_tag || id})? You can restore it later.`)) return;
    const response = await fetch(`/api/livestock/${encodeURIComponent(id)}/archive`, { method: 'PUT' });
    if (!response.ok) {
        const error = await response.json().catch(() => ({}));
        throw new Error(error.error || 'Could not archive animal');
    }
    await loadLivestock();
    if (currentView === 'archived') await loadArchivedAnimals();
    showAlert('Animal archived. You can restore it from Archived Animals.', 'success');
}

async function restoreAnimal(id) {
    const animal = cachedArchivedAnimals.find(item => String(item.id) === String(id));
    if (!animal || !canModifyAnimal(animal)) {
        showAlert('You can only restore your own animal records.', 'warning');
        return;
    }
    const response = await fetch(`/api/livestock/${encodeURIComponent(id)}/restore`, { method: 'PUT' });
    if (!response.ok) {
        const error = await response.json().catch(() => ({}));
        throw new Error(error.error || 'Could not restore animal');
    }
    await loadArchivedAnimals();
    await loadLivestock();
    showAlert('Animal restored to the active herd.', 'success');
}

function escapeProfileText(value) {
    return String(value ?? '').replace(/[&<>"']/g, character => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    })[character]);
}

async function viewDetails(id) {
    const animal = cachedAnimals.find(a => String(a.id) === String(id))
        || cachedSoldAnimals.find(a => String(a.id) === String(id))
        || cachedDeadAnimals.find(a => String(a.id) === String(id))
        || cachedArchivedAnimals.find(a => String(a.id) === String(id))
        || cachedMarketplace.find(a => String(a.id) === String(id));
    if (!animal) {
        showAlert('Animal not found', 'danger');
        return;
    }
    try {
        const detailResponse = await fetch('/api/livestock/' + encodeURIComponent(id));
        if (detailResponse.ok) animal = await detailResponse.json();
    } catch (error) {
        console.warn('Could not refresh animal detail:', error);
    }
    currentDetailAnimal = animal;

    document.getElementById('viewModalBody').innerHTML = `
        <div id="detail-photos"></div>
        <div class="row">
            <div class="col-md-6">
                <p><strong>Species:</strong> ${animal.species}</p>
                <p><strong>Breed:</strong> ${animal.breed}</p>
                <p><strong>Gender:</strong> ${animal.gender}</p>
                <p><strong>Classification:</strong> ${animal.classification}</p>
                <p><strong>Age:</strong> ${calculateAgeFromDateOfBirth(animal.date_of_birth) ?? animal.age} years</p>
                <p><strong>Weight:</strong> ${animal.weight} kg</p>
            </div>
            <div class="col-md-6">
                <p><strong>Status:</strong> ${statusBadgeHtml(animal)}</p>
                <p><strong>Health Status:</strong> <span class="badge ${animal.health_status === 'Healthy' ? 'bg-success' : 'bg-danger'}">${animal.health_status}</span></p>
                <p><strong>Vaccination:</strong> ${animal.vaccination_status || 'N/A'}</p>
                <p><strong>Production Type:</strong> ${animal.production_type || 'N/A'}</p>
                <p><strong>Location:</strong> ${animal.location || 'N/A'}</p>
                <p><strong>ID Tag:</strong> ${animal.id_tag || 'N/A'}</p>
                <p><strong>RFID Tag:</strong> ${escapeProfileText(animal.rfid_tag || 'N/A')}</p>
                <p><strong>Colour:</strong> ${escapeProfileText(animal.colour || 'N/A')}</p>
                <p><strong>Markings:</strong> ${escapeProfileText(animal.markings || 'N/A')}</p>
                <p><strong>Dam record:</strong> ${escapeProfileText(animal.dam_id || 'Not recorded')}</p>
                <p><strong>Sire record:</strong> ${escapeProfileText(animal.sire_id || 'Not recorded')}</p>
                <p><strong>Offspring:</strong> ${(animal.offspring_ids || []).map(escapeProfileText).join(', ') || 'None recorded'}</p>
                <p><strong>Price:</strong> ${formatPrice(animal.price)}</p>
                <p><strong>Seller:</strong> ${animal.created_by || 'N/A'}</p>
            </div>
        </div>
        <div id="detail-buy"></div>
        <hr>
        <p><strong>Date of Birth:</strong> ${animal.date_of_birth || 'N/A'}</p>
        <p><strong>Acquisition Date:</strong> ${animal.acquisition_date || 'N/A'}</p>
        <p><strong>Notes:</strong> ${animal.notes || 'None'}</p>
        <p><strong>Created By:</strong> ${animal.created_by || 'N/A'}</p>
        ${animal.archived ? '<p><strong>Archived:</strong> ' + (animal.archived_at ? new Date(animal.archived_at).toLocaleString() : 'Yes') + '</p>' : ''}
        ${animal.restored_at ? '<p><strong>Last restored:</strong> ' + new Date(animal.restored_at).toLocaleString() + '</p>' : ''}
        <p><strong>Updated By:</strong> ${animal.updated_by || 'N/A'}</p>
        <h6 class="mt-3">Ownership history</h6>
        <div class="list-group list-group-flush mb-3">
            ${(animal.ownership_history || []).map(event => '<div class="list-group-item px-0"><strong>' + escapeProfileText(event.owner_name || event.owner_email || 'Owner') + '</strong><div class="small text-muted">' + escapeProfileText(event.reason || 'Ownership recorded') + ' · ' + (event.started_at ? new Date(event.started_at).toLocaleDateString() : 'Date not recorded') + '</div></div>').join('') || '<div class="text-muted small">No ownership changes recorded.</div>'}
        </div>
        <p><small class="text-muted">Created: ${animal.created_at ? new Date(animal.created_at).toLocaleString() : 'N/A'} | Updated: ${animal.updated_at ? new Date(animal.updated_at).toLocaleString() : 'N/A'}</small></p>
        <hr>
        <div class="d-flex justify-content-between align-items-center mb-2">
            <h6 class="mb-0"><i class="bi bi-clipboard2-pulse me-1"></i>Health Records</h6>
            <button class="btn btn-sm btn-outline-success" id="detail-add-health" style="display:none">
                <i class="bi bi-plus-lg"></i> Add Health Record
            </button>
        </div>
        <div id="detail-health-records" class="small text-muted">Loading health records…</div>
    `;

    renderDetailPhotos(animal);

    const archiveButton = document.getElementById('view-archive-btn');
    const restoreButton = document.getElementById('view-restore-btn');
    const editButton = document.getElementById('view-edit-btn');
    const deadButton = document.getElementById('view-dead-btn');
    const canManage = canModifyAnimal(animal);
    if (archiveButton) {
        archiveButton.style.display = canManage && !animal.archived ? 'inline-flex' : 'none';
        archiveButton.onclick = async () => {
            try {
                await archiveAnimal(animal.id);
                bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            } catch (error) { showAlert(error.message, 'danger'); }
        };
    }
    if (restoreButton) {
        restoreButton.style.display = canManage && animal.archived ? 'inline-flex' : 'none';
        restoreButton.onclick = async () => {
            try {
                await restoreAnimal(animal.id);
                bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            } catch (error) { showAlert(error.message, 'danger'); }
        };
    }
    if (editButton) editButton.style.display = canManage && !animal.archived ? 'inline-flex' : 'none';
    if (deadButton) deadButton.style.display = canManage && !animal.archived && animal.status !== 'SOLD' ? 'inline-flex' : 'none';

    const buyContainer = document.getElementById('detail-buy');
    if (currentUser.role === 'BUYER' && animal.for_sale !== false && !animal.pending_request) {
        const buyBtn = document.createElement('button');
        buyBtn.className = 'btn btn-success w-100 mb-2';
        buyBtn.innerHTML = '<i class="bi bi-bag-check"></i> Request to Buy';
        buyBtn.addEventListener('click', () => {
            bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            openBuyModal(animal.id);
        });
        buyContainer.appendChild(buyBtn);
    }

    const addHealthBtn = document.getElementById('detail-add-health');
    if (canModifyAnimal(animal)) {
        addHealthBtn.style.display = 'inline-block';
        addHealthBtn.addEventListener('click', () => openHealthRecordModal(animal.id));
    }

    // Let the user jump straight from viewing an animal to editing it
    const editBtn = document.getElementById('view-edit-btn');
    if (editBtn) {
        const canModify = canModifyAnimal(animal);
        editBtn.style.display = canModify ? '' : 'none';
        editBtn.onclick = () => {
            bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            editAnimal(animal.id);
        };
    }

    // Allow marking a live animal as dead straight from the details view
    const deadBtn = document.getElementById('view-dead-btn');
    if (deadBtn) {
        const canMark = canModifyAnimal(animal) && animalStatus(animal) === 'ACTIVE';
        deadBtn.style.display = canMark ? '' : 'none';
        deadBtn.onclick = () => {
            bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            markAnimalDead(animal.id);
        };
    }

    new bootstrap.Modal(document.getElementById('viewModal')).show();
    loadHealthRecordsIntoDetail(animal);
}

function renderDetailPhotos(animal) {
    const container = document.getElementById('detail-photos');
    const photoUrls = Array.isArray(animal.photo_urls) ? animal.photo_urls : [];
    if (photoUrls.length === 0) return;

    const main = document.createElement('img');
    main.className = 'detail-photo mb-2';
    main.alt = `${animal.species} photo`;
    main.src = photoUrls[0];
    container.appendChild(main);

    if (photoUrls.length > 1) {
        const thumbs = document.createElement('div');
        thumbs.className = 'd-flex gap-2 mb-3 flex-wrap';
        photoUrls.forEach((url, index) => {
            const thumb = document.createElement('img');
            thumb.className = 'detail-photo-thumb' + (index === 0 ? ' active' : '');
            thumb.alt = `Photo ${index + 1}`;
            thumb.src = url;
            thumb.addEventListener('click', () => {
                main.src = url;
                thumbs.querySelectorAll('.detail-photo-thumb').forEach(t => t.classList.remove('active'));
                thumb.classList.add('active');
            });
            thumbs.appendChild(thumb);
        });
        container.appendChild(thumbs);
    }
}

async function loadHealthRecordsIntoDetail(animal) {
    const container = document.getElementById('detail-health-records');
    if (!container) return;
    try {
        const response = await fetch(`/api/livestock/${encodeURIComponent(animal.id)}/health-records`);
        if (!response.ok) {
            container.textContent = 'Health records are unavailable right now.';
            return;
        }
        const records = await response.json();
        container.innerHTML = '';
        if (records.length === 0) {
            container.textContent = 'No health records recorded yet.';
            return;
        }
        records.forEach(record => {
            const item = document.createElement('div');
            item.className = 'border rounded p-2 mb-2';
            const head = document.createElement('div');
            head.className = 'd-flex justify-content-between align-items-center';
            const title = document.createElement('span');
            title.className = 'fw-semibold';
            title.textContent = `${record.type} - ${record.record_date || 'date unknown'}`;
            head.appendChild(title);
            if (canModifyAnimal(animal)) {
                const del = document.createElement('button');
                del.className = 'btn btn-sm btn-outline-danger';
                del.innerHTML = '<i class="bi bi-trash"></i>';
                del.title = 'Delete record';
                del.addEventListener('click', () => deleteHealthRecord(animal.id, record.id));
                head.appendChild(del);
            }
            item.appendChild(head);
            const meta = document.createElement('div');
            meta.className = 'text-muted';
            const parts = [];
            if (record.vet) parts.push(`Vet: ${record.vet}`);
            if (record.next_due_date) parts.push(`Next due: ${record.next_due_date}`);
            meta.textContent = parts.join(' · ') || ' ';
            item.appendChild(meta);
            if (record.notes) {
                const notes = document.createElement('div');
                notes.textContent = record.notes;
                item.appendChild(notes);
            }
            container.appendChild(item);
        });
    } catch (error) {
        container.textContent = 'Could not load health records.';
    }
}

function openHealthRecordModal(livestockId) {
    pendingHealthRecordAnimalId = livestockId;
    const animal = currentDetailAnimal || {};
    document.getElementById('health-record-animal').textContent =
        `${animal.species || ''} ${animal.breed || ''} (${animal.id_tag || livestockId})`.trim();
    document.getElementById('hr-type').value = 'Vaccination';
    document.getElementById('hr-date').value = new Date().toISOString().slice(0, 10);
    document.getElementById('hr-next-due').value = '';
    document.getElementById('hr-vet').value = '';
    document.getElementById('hr-notes').value = '';
    new bootstrap.Modal(document.getElementById('healthRecordModal')).show();
}

async function saveHealthRecord() {
    if (!pendingHealthRecordAnimalId) return;
    const btn = document.getElementById('save-health-record-btn');
    btn.disabled = true;
    try {
        const body = {
            type: document.getElementById('hr-type').value,
            record_date: document.getElementById('hr-date').value,
            vet: document.getElementById('hr-vet').value,
            notes: document.getElementById('hr-notes').value,
            next_due_date: document.getElementById('hr-next-due').value || null
        };
        const response = await fetch(
            `/api/livestock/${encodeURIComponent(pendingHealthRecordAnimalId)}/health-records`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(body)
            });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(result.error || 'Could not save the health record');
        }
        bootstrap.Modal.getInstance(document.getElementById('healthRecordModal'))?.hide();
        showAlert('Health record saved', 'success');
        if (currentDetailAnimal) {
            loadHealthRecordsIntoDetail(currentDetailAnimal);
            // A vaccination marks the animal as vaccinated on the server
            if (body.type === 'Vaccination') {
                currentDetailAnimal.vaccination_status = 'Vaccinated';
            }
        }
        loadVaccinationReminders();
    } catch (error) {
        showAlert(error.message, 'danger');
    } finally {
        btn.disabled = false;
    }
}

async function deleteHealthRecord(livestockId, recordId) {
    if (!window.confirm('Delete this health record?')) return;
    try {
        const response = await fetch(
            `/api/livestock/${encodeURIComponent(livestockId)}/health-records/${encodeURIComponent(recordId)}`,
            { method: 'DELETE' });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(result.error || 'Could not delete the health record');
        }
        showAlert('Health record deleted', 'success');
        if (currentDetailAnimal) loadHealthRecordsIntoDetail(currentDetailAnimal);
        loadVaccinationReminders();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

/* ---------------- In-app notifications ---------------- */

