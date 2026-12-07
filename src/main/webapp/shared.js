// Shared browser helpers used by the dashboard and livestock form pages.

// Close a form/detail window when opened separately; otherwise return to the dashboard.
function closePage() {
    window.close();
    setTimeout(() => {
        if (!window.closed) {
            if (window.history.length > 1) {
                window.history.back();
            } else {
                window.location.replace('/index.html');
            }
        }
    }, 200);
}

// Calculate completed years, returning null for missing, invalid or future dates.
function calculateAgeFromDateOfBirth(dateOfBirth) {
    if (!dateOfBirth) return null;
    const dob = new Date(dateOfBirth);
    if (Number.isNaN(dob.getTime())) return null;

    const today = new Date();
    if (dob > today) return null;

    let age = today.getFullYear() - dob.getFullYear();
    const monthDiff = today.getMonth() - dob.getMonth();
    if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < dob.getDate())) age--;
    return age < 0 ? null : age;
}

// Render safe text in the page's alert region. Both pages use the same helper.
function showAlert(message, type) {
    const alertDiv = document.createElement('div');
    alertDiv.className = `alert alert-${type} alert-dismissible fade show`;
    alertDiv.role = 'alert';

    const messageSpan = document.createElement('span');
    messageSpan.textContent = message;
    alertDiv.appendChild(messageSpan);

    const closeButton = document.createElement('button');
    closeButton.type = 'button';
    closeButton.className = 'btn-close';
    closeButton.setAttribute('data-bs-dismiss', 'alert');
    alertDiv.appendChild(closeButton);

    const container = document.getElementById('alerts')
        || document.querySelector('.container-xl')
        || document.querySelector('.container');
    if (!container) return;
    if (container.id === 'alerts') container.appendChild(alertDiv);
    else container.insertBefore(alertDiv, container.firstChild);

    setTimeout(() => alertDiv.remove(), 5000);
}
