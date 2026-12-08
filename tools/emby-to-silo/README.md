# Emby to Silo account migration

`migrate.py` copies every Emby user to Silo. Each person gets a Silo account with
the same username, a default profile, and a temporary password. Silo makes them
choose their own password at first sign-in.

Emby passwords do not move. Emby stores them as one-way hashes.

## Before you start

1. Emby API key: Emby dashboard, Advanced, API Keys, New.
2. Silo API key: Silo web, Settings, API keys. Create it on an admin account.
   Scope `admin:users` is enough.
3. Run the script on a computer that reaches both servers, usually one on your home network.
   Python 3.9 or newer. No packages to install.

## Optional: email addresses

Silo needs an email per account. The script uses, in order:

1. The address in `--emails emails.csv` (columns `emby_username,email`).
2. The Emby Connect address, if the user linked one.
3. A placeholder, `name@no-email.invalid`. The account works. Password reset by email does not.

## Run

```sh
export EMBY_API_KEY=...
export SILO_API_KEY=sa_...

# Dry run: lists what would happen, changes nothing
python3 migrate.py --emby http://192.168.1.20:8096 --silo https://your-silo-address

# Create the accounts
python3 migrate.py --emby http://192.168.1.20:8096 --silo https://your-silo-address --apply
```

Options:

- `--skip NAME` leaves one Emby user out. Repeat as needed.
- `--include-disabled` and `--include-hidden` copy users Emby marks disabled or hidden.
- `--emby-insecure` accepts a self-signed Emby certificate.

Users already on Silo, matched by username or email, are left untouched.
Emby administrators become ordinary Silo users. Promote them in Silo if wanted.

## Output

`silo-accounts.csv`, readable only by you, lists each username and temporary password.
Send each person only their own line, then delete the file.

## Watch history

Silo imports Emby watch history, resume points and favourites itself:
Silo web, Settings, History import. Add the Emby server as a source, match each
Emby user to the new Silo account, and start the import. Run it after the accounts exist.
