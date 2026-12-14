'use strict';

async function showPage(name) {
  if ((name === 'users' || name === 'audit') && !isAdmin()) {
    throw new Error('Этот раздел доступен только администратору.');
  }
  app.page = name;
  clearError('message');
  for (const page of document.querySelectorAll('.page')) page.hidden = page.id !== 'page-' + name;
  for (const button of document.querySelectorAll('[data-page]')) {
    if (button.dataset.page === name) button.setAttribute('aria-current', 'page');
    else button.removeAttribute('aria-current');
  }
  if (name === 'orders' || name === 'clients' || name === 'designers') await loadReferences();
  if (name === 'orders') await loadOrders();
  if (name === 'clients') renderClients();
  if (name === 'designers') renderDesigners();
  if (name === 'summary') await loadSummary();
  if (name === 'users') await loadUsers();
  if (name === 'audit') await loadAudit();
}

function initApplication() {
  for (const button of document.querySelectorAll('[data-page]')) {
    button.addEventListener('click', () => runAction(() => showPage(button.dataset.page), 'message', button));
  }
  for (const button of document.querySelectorAll('[data-close]')) {
    button.addEventListener('click', () => byId(button.dataset.close).close());
  }
  // Временные пароли не остаются в полях закрытых окон.
  byId('user-dialog').addEventListener('close', () => {
    byId('user-form').elements.temporaryPassword.value = '';
  });
  byId('reset-password-dialog').addEventListener('close', () => byId('reset-password-form').reset());
  initAuth();
  initOrders();
  initReferences();
  initAdmin();
  runAction(restoreSession);
}

initApplication();
