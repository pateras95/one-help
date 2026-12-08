export default {
  brandPanel: {
    loginTitle: 'Help is waiting for someone to say "count me in."',
    loginMessage: 'Sign in to see actions near you and pick up right where you left off.',
    registerTitle: 'Become the next link in a chain of help.',
    registerMessage: 'One simple sign-up connects you with verified organizations and actions that need exactly you.'
  },
  roles: {
    volunteer: 'Volunteer',
    organizer: 'Organizer',
    moderator: 'Moderator',
    administrator: 'Administrator'
  },
  login: {
    subtitle: 'Sign in to continue.',
    emailLabel: 'Email',
    passwordLabel: 'Password',
    showPassword: 'Show password',
    hidePassword: 'Hide password',
    sessionNote: 'This is a mocked sign-in — your session stays saved on this device until you log out. There is no real account or server behind it.',
    sessionNoteApi: 'Your session is kept only in memory for this tab — reloading the page restores it automatically as long as you stay signed in.',
    submit: 'Sign in',
    submitting: 'Signing in...',
    noAccount: "Don't have an account?",
    registerLink: 'Create one',
    backToActions: 'Back to actions',
    demoTitle: 'Demo accounts (development)',
    demoVolunteer: 'Volunteer: {email} / {password}',
    demoOrganizer: 'Organizer: {email} / {password}',
    apiModeNote: 'Connected to the real backend — there are no demo accounts here. Register a new volunteer account to sign in.'
  },
  register: {
    subtitle: 'Become a OneHelp volunteer.',
    firstNameLabel: 'First name',
    lastNameLabel: 'Last name',
    emailLabel: 'Email',
    passwordLabel: 'Password',
    confirmPasswordLabel: 'Confirm password',
    termsLabel: 'I accept the terms of use.',
    submit: 'Create account',
    submitting: 'Creating account...',
    haveAccount: 'Already have an account?',
    loginLink: 'Sign in',
    organizerNote: 'Standard registration creates a volunteer account. Organization representatives can apply after registering:',
    organizerNoteLink: 'Learn how to become an organizer'
  },
  validation: {
    required: 'This field is required.',
    invalidEmail: 'Enter a valid email address.',
    passwordTooShort: 'Password must be at least {min} characters.',
    passwordMismatch: 'Passwords do not match.',
    termsRequired: 'You must accept the terms of use.'
  },
  errors: {
    invalidCredentials: 'Incorrect email or password.',
    unknownEmail: 'No account was found with that email.',
    invalidPassword: 'Incorrect password.',
    duplicateEmail: 'An account with that email already exists.',
    invalidSession: 'Your session is no longer valid. Please sign in again.',
    accountSuspended: 'This account has been suspended. Please contact an administrator.',
    generic: 'Something went wrong. Please try again.'
  },
  notifications: {
    loginSuccess: 'Signed in successfully.',
    registerSuccess: 'Account created successfully.',
    logoutSuccess: 'Signed out.'
  },
  account: {
    emailLabel: 'Email',
    roleLabel: 'Role',
    logout: 'Log out'
  },
  placeholder: {
    signedInAs: 'Signed in as {name}',
    roleLine: 'Role: {role}',
    comingSoon: 'The full feature will be added in a later phase.'
  },
  unauthorized: {
    title: 'Unauthorized access',
    message: 'You do not have permission to access this page.',
    backHome: 'Back to home'
  }
}
