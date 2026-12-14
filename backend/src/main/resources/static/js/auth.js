'use strict';


async function refreshAccessToken() {
  if (app.closingSession) return false;
  if (!app.refreshPromise) {
    const session = app.sessionNumber;
    app.refreshPromise = (async () => {
      try {
        const response = await fetch('/api/auth/refresh', {
          method: 'POST',
          credentials: 'same-origin',
          headers: {'Content-Type': 'application/json'},
          body: '{}'
        });
        if (!response.ok) return false;
        const data = await response.json();
        if (session !== app.sessionNumber || app.closingSession) return false;
        app.token = data.accessToken;
        app.user = data.user;
        return true;
      } catch {
        return false;
      } finally {
        app.refreshPromise = null;
      }
    })();
  }
  return app.refreshPromise;
}

function showLogin() {
  app.sessionNumber++;
  app.token = null;
  app.user = null;
  app.clients = [];
  app.designers = [];
  app.closingSession = false;
  resetOrders();
  resetAdminPages();
  for (const dialog of document.querySelectorAll('dialog[open]')) dialog.close();
  for (const form of document.querySelectorAll('dialog form')) form.reset();
  byId('password-form').reset();
  byId('login-password').value = '';
  byId('app-view').hidden = true;
  byId('password-view').hidden = true;
  byId('loading').hidden = true;
  byId('login-view').hidden = false;
  clearError('login-error');
}

async function login(form) {
  const data = await api('/auth/login', jsonRequest('POST', {
    email: form.elements.email.value.trim(),
    password: form.elements.password.value,
    clientType: 'WEB'
  }), false);
  app.sessionNumber++;
  app.token = data.accessToken;
  app.user = data.user;
  form.elements.password.value = '';
  clearError('message');
  await enterApplication();
}

function updateUserHeader() {
  const role = highestRole(app.user);
  byId('user-info').textContent = app.user.displayName + ' (' + app.user.email + ') — ' + roleNames[role];
  const descriptions = {
    VIEWER: 'Вы можете просматривать данные и выгружать заказы в CSV.',
    MANAGER: 'Вы можете создавать и изменять заказы, работать с заметками, архивом и импортом CSV.',
    ADMIN: 'Вам доступны заказы, справочники, управление пользователями и журнал аудита.'
  };
  byId('role-description').textContent = descriptions[role];
  for (const item of document.querySelectorAll('.admin-only')) item.hidden = !isAdmin();
  for (const item of document.querySelectorAll('.manager-only')) item.hidden = !canEditOrders();
}

async function enterApplication() {
  byId('loading').hidden = true;
  byId('login-view').hidden = true;
  if (app.user.passwordChangeRequired) {
    showPasswordForm();
    return;
  }
  byId('password-view').hidden = true;
  byId('app-view').hidden = false;
  updateUserHeader();
  await showPage('orders');
}

async function logout() {
  app.closingSession = true;
  // Дожидаемся уже начатого refresh, иначе его cookie может прийти после logout.
  if (app.refreshPromise) await app.refreshPromise;
  let errorMessage = '';
  try {
    const response = await fetch('/api/auth/logout', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {'Content-Type': 'application/json'},
      body: '{}'
    });
    if (!response.ok) errorMessage = 'Сервер не подтвердил выход. Повторите выход после восстановления связи.';
  } catch {
    errorMessage = 'Нет связи с сервером: серверный сеанс не завершён. Повторите выход после восстановления связи.';
  }
  showLogin();
  if (errorMessage) showText('message', errorMessage, true);
  else clearError('message');
}

function showPasswordForm() {
  const initial = app.user.passwordChangeRequired;
  byId('password-form').reset();
  clearError('password-error');
  byId('password-title').textContent = initial ? 'Смените временный пароль' : 'Смена пароля';
  byId('password-user').textContent = app.user.displayName + ' — ' + app.user.email;
  byId('password-reason').textContent = initial
    ? 'Для продолжения работы задайте свой пароль. После сохранения войдите с новым паролем.'
    : 'После смены пароля нужно войти заново.';
  byId('current-password-field').hidden = initial;
  byId('current-password').required = !initial;
  byId('password-cancel').hidden = initial;
  byId('password-view').hidden = false;
  byId('app-view').hidden = true;
}

function validatePassword(password, email) {
  if (password.length < 12 || new TextEncoder().encode(password).length > 72) {
    throw new Error('Пароль должен содержать не менее 12 символов и не более 72 байт UTF-8.');
  }
  if (!/\p{Lowercase}/u.test(password) || !/\p{Uppercase}/u.test(password)
      || !/\p{Nd}/u.test(password) || !/[^\p{L}\p{Nd}]/u.test(password)) {
    throw new Error('Добавьте строчную и заглавную буквы, цифру и специальный символ.');
  }
  const name = email.split('@')[0].toLowerCase();
  if (name.length >= 4 && password.toLowerCase().includes(name)) {
    throw new Error('Пароль не должен содержать имя из электронной почты.');
  }
}

async function savePassword(form) {
  const initial = app.user.passwordChangeRequired;
  const password = form.elements.newPassword.value;
  if (password !== form.elements.repeatPassword.value) throw new Error('Пароли не совпадают.');
  validatePassword(password, app.user.email);
  if (app.refreshPromise) await app.refreshPromise;
  const body = {newPassword: password};
  if (!initial) body.currentPassword = form.elements.currentPassword.value;
  await api(initial ? '/auth/change-initial-password' : '/auth/change-password', jsonRequest('POST', body));
  showLogin();
  showText('message', 'Пароль изменён. Войдите с новым паролем.');
}

async function restoreSession() {
  if (await refreshAccessToken()) await enterApplication();
  else showLogin();
}

function initAuth() {
  bindForm('login-form', 'login-error', login);
  bindForm('password-form', 'password-error', savePassword);
  bindClick('logout', logout);
  bindClick('password-logout', logout);
  bindClick('change-password', showPasswordForm);
  bindClick('password-cancel', () => {
    byId('password-form').reset();
    byId('password-view').hidden = true;
    byId('app-view').hidden = false;
  });
}
