let firebaseNotificationRepositoryPromise = null;
let firebaseForegroundUnsubscribe = null;

async function getFirebaseNotificationRepository() {
    if (!currentUser?.email) return null;
    try {
        const repository = await (firebaseNotificationRepositoryPromise ||= import("./firebase-notification-repository.js"));
        const [{ auth }, { onAuthStateChanged }] = await Promise.all([
            import("./firebase-auth.js"),
            import("https://www.gstatic.com/firebasejs/12.6.0/firebase-auth.js")
        ]);
        const user = auth.currentUser || await new Promise(resolve => {
            let unsubscribe = () => {};
            unsubscribe = onAuthStateChanged(auth, value => {
                unsubscribe();
                resolve(value);
            }, () => resolve(null));
        });
        if (!user?.email || user.email.trim().toLowerCase() !== currentUser.email.trim().toLowerCase()) return null;
        return repository;
    } catch (error) {
        console.info("Firebase notifications are not active on this deployment:", error.message);
        return null;
    }
}

async function loadNotifications() {
    if (!currentUser) return;
    try {
        const firebaseRepository = await getFirebaseNotificationRepository();
        if (firebaseRepository) {
            cachedNotifications = await firebaseRepository.listMyNotifications();
            if (typeof Notification !== "undefined" && Notification.permission === "granted" && !firebaseForegroundUnsubscribe) {
                firebaseForegroundUnsubscribe = await firebaseRepository.subscribeToForegroundNotifications(async payload => {
                    await loadNotifications();
                    renderNotifications();
                    const title = payload.notification?.title || "Livestock reminder";
                    const body = payload.notification?.body || "";
                    showAlert(body ? `${title}: ${body}` : title, "info");
                });
            }
            return;
        }
        const response = await fetch('/api/notifications/');
        if (!response.ok) return;
        cachedNotifications = await response.json();
    } catch (error) {
        console.error('Error loading notifications:', error);
    }
}

async function refreshNotificationBadge() {
    if (!currentUser) return;
    try {
        const firebaseRepository = await getFirebaseNotificationRepository();
        if (firebaseRepository) {
            updateNotificationBadge(cachedNotifications.filter(item => !item.read).length);
            return;
        }
        const response = await fetch('/api/notifications/unread-count');
        if (!response.ok) return;
        const data = await response.json();
        updateNotificationBadge(Number(data.unread) || 0);
    } catch (error) {
        // Badge refresh is best-effort
    }
}

function updateNotificationBadge(unread) {
    const badge = document.getElementById('notification-badge');
    if (!badge) return;
    badge.textContent = unread > 99 ? '99+' : String(unread);
    badge.style.display = unread > 0 ? 'inline-block' : 'none';
}

function renderNotifications() {
    const list = document.getElementById('notification-list');
    if (!list) return;
    refreshNotificationBadge();
    list.innerHTML = '';
    if (cachedNotifications.length === 0) {
        const empty = document.createElement('div');
        empty.className = 'text-muted text-center py-3 small';
        empty.textContent = 'No notifications yet.';
        list.appendChild(empty);
        return;
    }
    cachedNotifications.forEach(notification => {
        const item = document.createElement('button');
        item.type = 'button';
        item.className = 'notification-item' + (notification.read ? '' : ' unread');

        const title = document.createElement('div');
        title.className = 'title';
        title.textContent = notification.title || notification.type || 'Notification';
        item.appendChild(title);

        if (notification.message) {
            const message = document.createElement('div');
            message.className = 'message';
            message.textContent = notification.message;
            item.appendChild(message);
        }

        const time = document.createElement('div');
        time.className = 'time';
        time.textContent = notification.created_at
            ? new Date(notification.created_at).toLocaleString() : '';
        item.appendChild(time);

        item.addEventListener('click', async () => {
            if (!notification.read) {
                try {
                    const firebaseRepository = await getFirebaseNotificationRepository();
                    if (firebaseRepository) {
                        await firebaseRepository.markMyNotificationRead(notification.id);
                    } else {
                        const response = await fetch(`/api/notifications/${encodeURIComponent(notification.id)}/read`,
                            { method: 'PUT' });
                        if (!response.ok) throw new Error('Could not mark notification as read');
                    }
                    notification.read = true;
                    item.classList.remove('unread');
                    await refreshNotificationBadge();
                } catch (error) {
                    // Non-blocking
                }
            }
        });
        list.appendChild(item);
    });
}

async function markAllNotificationsRead() {
    try {
        const firebaseRepository = await getFirebaseNotificationRepository();
        if (firebaseRepository) {
            await firebaseRepository.markAllMyNotificationsRead(cachedNotifications);
        } else {
            const response = await fetch('/api/notifications/read-all', { method: 'PUT' });
            if (!response.ok) throw new Error('Could not mark all notifications as read');
        }
        cachedNotifications.forEach(n => { n.read = true; });
        renderNotifications();
    } catch (error) {
        showAlert('Could not update notifications', 'danger');
    }
}


async function enableWebPushNotifications() {
    try {
        const repository = await getFirebaseNotificationRepository();
        if (!repository) throw new Error("Sign in with the matching Firebase account to enable push notifications.");
        await repository.registerMyWebFcmToken();
        if (!firebaseForegroundUnsubscribe) {
            firebaseForegroundUnsubscribe = await repository.subscribeToForegroundNotifications(async payload => {
                await loadNotifications();
                renderNotifications();
                const title = payload.notification?.title || "Livestock reminder";
                const body = payload.notification?.body || "";
                showAlert(body ? `${title}: ${body}` : title, "info");
            });
        }
        showAlert("Web push notifications are enabled on this browser.", "success");
    } catch (error) {
        showAlert(error.message || "Could not enable Web Push notifications.", "warning");
    }
}

document.addEventListener("DOMContentLoaded", () => {
    document.getElementById("notifications-enable-push")?.addEventListener("click", enableWebPushNotifications);
});

/* ---------------- Marketplace (BUYER) ---------------- */

async function loadMarketplace() {
    if (!currentUser) return;
    try {
        const response = await fetch('/api/livestock/marketplace');
        if (!response.ok) return;
        cachedMarketplace = await response.json();
        renderMarketplace();
        if (currentView === 'purchases') renderPurchases();
    } catch (error) {
        console.error('Error loading marketplace:', error);
    }
}

function renderMarketplace() {
    const grid = document.getElementById('marketplace-grid');
    if (!grid) return;

    const search = (document.getElementById('marketplace-search')?.value || '').toLowerCase();
    const species = document.getElementById('marketplace-species')?.value || '';
    const gender = document.getElementById('marketplace-gender')?.value || '';
    const maxPriceRaw = document.getElementById('marketplace-max-price')?.value || '';
    const maxPrice = maxPriceRaw === '' ? null : Number(maxPriceRaw);
    const sort = document.getElementById('marketplace-sort')?.value || '';

    const animals = cachedMarketplace.filter(a => {
        if (species && a.species !== species) return false;
        if (gender && (a.gender || '') !== gender) return false;
        if (maxPrice !== null && !Number.isNaN(maxPrice)) {
            const price = Number(a.price);
            if (Number.isNaN(price) || price > maxPrice) return false;
        }
        if (search) {
            const haystack = `${a.species} ${a.breed} ${a.id_tag || ''} ${a.location || ''}`.toLowerCase();
            if (!haystack.includes(search)) return false;
        }
        return true;
    });

    const byNumber = (key, direction) => (a, b) => {
        const valueA = a[key];
        const valueB = b[key];
        const numberA = valueA === null || valueA === undefined || valueA === '' ? NaN : Number(valueA);
        const numberB = valueB === null || valueB === undefined || valueB === '' ? NaN : Number(valueB);
        const validA = Number.isFinite(numberA);
        const validB = Number.isFinite(numberB);
        if (!validA || !validB) return validA === validB ? 0 : validA ? -1 : 1;
        return (numberA - numberB) * direction;
    };
    if (sort === 'price_asc') animals.sort(byNumber('price', 1));
    else if (sort === 'price_desc') animals.sort(byNumber('price', -1));
    else if (sort === 'age_asc') animals.sort(byNumber('age', 1));
    else if (sort === 'age_desc') animals.sort(byNumber('age', -1));
    else animals.sort((a, b) => new Date(b.created_at || b.date || 0) - new Date(a.created_at || a.date || 0));

    grid.innerHTML = '';
    if (animals.length === 0) {
        const empty = document.createElement('div');
        empty.className = 'col-12 text-center text-muted py-4';
        empty.textContent = 'No livestock match your filters right now.';
        grid.appendChild(empty);
        return;
    }

    animals.forEach(animal => {
        const col = document.createElement('div');
        col.className = 'col-6 col-md-4 col-lg-3';

        const card = document.createElement('div');
        card.className = 'marketplace-card';

        const photoUrls = Array.isArray(animal.photo_urls) ? animal.photo_urls : [];
        if (photoUrls.length > 0) {
            const img = document.createElement('img');
            img.className = 'animal-photo';
            img.alt = `${animal.species} photo`;
            img.loading = 'lazy';
            img.src = photoUrls[0];
            card.appendChild(img);
        } else {
            const placeholder = document.createElement('div');
            placeholder.className = 'animal-photo-placeholder';
            placeholder.innerHTML = '<i class="bi bi-image"></i>';
            card.appendChild(placeholder);
        }

        const body = document.createElement('div');
        body.className = 'card-body d-flex flex-column gap-1';

        const title = document.createElement('div');
        title.className = 'd-flex justify-content-between align-items-start';
        const name = document.createElement('strong');
        name.textContent = `${animal.species} - ${animal.breed}`;
        title.appendChild(name);
        const price = document.createElement('span');
        price.className = 'price';
        price.textContent = formatPrice(animal.price);
        title.appendChild(price);
        body.appendChild(title);

        const meta = document.createElement('div');
        meta.className = 'meta';
        const displayAge = calculateAgeFromDateOfBirth(animal.date_of_birth);
        meta.textContent = `${animal.gender || 'N/A'} · ${displayAge !== null ? displayAge : (animal.age ?? 'N/A')} yrs · ${animal.weight} kg`;
        body.appendChild(meta);

        const location = document.createElement('div');
        location.className = 'meta';
        location.textContent = `${animal.location || 'Location N/A'} · Seller: ${animal.created_by || 'N/A'}`;
        body.appendChild(location);

        const actions = document.createElement('div');
        actions.className = 'd-flex gap-2 align-items-center mt-2';

        const viewBtn = document.createElement('button');
        viewBtn.className = 'btn btn-sm btn-info';
        viewBtn.title = 'View details';
        viewBtn.innerHTML = '<i class="bi bi-eye"></i> View';
        viewBtn.addEventListener('click', () => viewDetails(animal.id));
        actions.appendChild(viewBtn);

        // Hide the Buy button once a purchase request is pending: the buyer
        // who made it sees that they are waiting for approval, and everyone
        // else sees that a purchase is already in progress.
        if (animal.pending_request && animal.pending_request_mine) {
            const badge = document.createElement('span');
            badge.className = 'badge bg-warning text-dark';
            badge.innerHTML = '<i class="bi bi-hourglass-split"></i> Waiting for approval';
            actions.appendChild(badge);
        } else if (animal.pending_request) {
            const badge = document.createElement('span');
            badge.className = 'badge bg-secondary';
            badge.innerHTML = `<i class="bi bi-lock"></i> Purchase pending${animal.pending_buyer ? ` by ${animal.pending_buyer}` : ''}`;
            actions.appendChild(badge);
        } else {
            const buyBtn = document.createElement('button');
            buyBtn.className = 'btn btn-sm btn-success';
            buyBtn.title = 'Buy';
            buyBtn.innerHTML = '<i class="bi bi-bag-check"></i> Buy';
            buyBtn.addEventListener('click', () => openBuyModal(animal.id));
            actions.appendChild(buyBtn);
        }

        body.appendChild(actions);
        card.appendChild(body);
        col.appendChild(card);
        grid.appendChild(col);
    });
}

async function openBuyModal(id) {
    const animal = cachedMarketplace.find(a => String(a.id) === String(id));
    if (!animal) {
        showAlert('Animal not found', 'danger');
        return;
    }
    pendingBuyId = id;

    document.getElementById('buy-animal-summary').textContent =
        `${animal.species} - ${animal.breed} (${animal.id_tag || animal.id}) from ${animal.created_by || 'seller'}`;
    document.getElementById('buy-price').value = animal.price || '';
    document.getElementById('buy-price-suggestion').textContent = 'Loading price suggestion...';

    new bootstrap.Modal(document.getElementById('buyModal')).show();

    try {
        const response = await fetch(`/api/pricing/suggestions?species=${encodeURIComponent(animal.species)}`);
        const suggestionEl = document.getElementById('buy-price-suggestion');
        if (response.ok) {
            const suggestion = await response.json();
            if (suggestion.suggested_price !== null && suggestion.suggested_price !== undefined) {
                suggestionEl.textContent = `Suggested price: R ${Number(suggestion.suggested_price).toLocaleString()} (based on ${suggestion.sample_size} similar listing(s))`;
                if (!document.getElementById('buy-price').value) {
                    document.getElementById('buy-price').value = suggestion.suggested_price;
                }
            } else {
                suggestionEl.textContent = 'No price data available yet - agree a price with the seller.';
            }
        } else {
            suggestionEl.textContent = '';
        }
    } catch (error) {
        document.getElementById('buy-price-suggestion').textContent = '';
    }
}

async function confirmBuy() {
    if (!pendingBuyId) return;
    const id = pendingBuyId;
    const price = document.getElementById('buy-price').value;

    const confirmBtn = document.getElementById('confirm-buy-btn');
    confirmBtn.disabled = true;
    try {
        const response = await fetch('/api/purchases', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ livestock_id: id, price: price === '' ? null : Number(price) })
        });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(result.error || 'Failed to submit purchase request');
        }
        bootstrap.Modal.getInstance(document.getElementById('buyModal'))?.hide();
        showAlert(`Purchase request submitted${price ? ` at R ${Number(price).toLocaleString()}` : ''}. Waiting for the seller's approval.`, 'success');
        pendingBuyId = null;
        await loadMarketplace();
        if (currentView === 'purchases') await loadMyPurchases();
    } catch (error) {
        showAlert(error.message, 'danger');
    } finally {
        confirmBtn.disabled = false;
    }
}

/* ---------------- Purchase Requests (SELLER/ADMIN) ---------------- */

async function loadPurchaseRequests() {
    if (!currentUser || currentUser.role === 'BUYER') return;
    try {
        const response = await fetch('/api/purchases/pending');
        if (!response.ok) return;
        cachedPurchaseRequests = await response.json();
        renderPurchaseRequests();
    } catch (error) {
        console.error('Error loading purchase requests:', error);
    }
}

function renderPurchaseRequests() {
    const tableBody = document.getElementById('requests-table-body');
    if (!tableBody) return;

    tableBody.innerHTML = '';
    if (cachedPurchaseRequests.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="5" class="text-center text-muted py-4">No purchase requests waiting for your approval.</td></tr>';
        return;
    }

    cachedPurchaseRequests.forEach(request => {
        const row = document.createElement('tr');
        const requested = request.created_at ? new Date(request.created_at).toLocaleString() : '-';
        row.innerHTML = `
            <td data-label="Animal"><strong>${request.animal_summary || request.livestock_id}</strong></td>
            <td data-label="Buyer">${request.buyer_name || request.buyer_email}</td>
            <td data-label="Offer Price">${formatPrice(request.price)}</td>
            <td data-label="Requested">${requested}</td>
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-success action-btn" data-action="approve" data-id="${request.id}" title="Approve">
                    <i class="bi bi-check-lg"></i> Approve
                </button>
                <button class="btn btn-sm btn-outline-danger action-btn" data-action="decline" data-id="${request.id}" title="Decline">
                    <i class="bi bi-x-lg"></i> Decline
                </button>
            </td>
        `;
        tableBody.appendChild(row);
    });

    tableBody.querySelectorAll('[data-action="approve"]').forEach(btn =>
        btn.addEventListener('click', () => resolvePurchaseRequest(btn.dataset.id, true)));
    tableBody.querySelectorAll('[data-action="decline"]').forEach(btn =>
        btn.addEventListener('click', () => resolvePurchaseRequest(btn.dataset.id, false)));
}

async function resolvePurchaseRequest(id, approve) {
    if (!approve && !window.confirm('Decline this purchase request?')) return;
    try {
        const response = await fetch(`/api/purchases/${id}/${approve ? 'approve' : 'decline'}`, { method: 'PUT' });
        const result = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(result.error || 'Failed to update the purchase request');
        }
        showAlert(result.message || (approve ? 'Purchase approved' : 'Purchase request declined'), 'success');
        await loadPurchaseRequests();
        await loadLivestock();
        if (approve) closePage();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

/* ---------------- Sales ---------------- */

function isForSale(animal) {
    return animal.for_sale !== false;
}

