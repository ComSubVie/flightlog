# Administrator guide

## Before you begin

Sign in with an `ADMIN` account. Administrators can use **Users & access** to manage account roles and pilot-manager assignments, and can manage shared airfields.

## Download a complete backup

1. Select **Data transfer** in the sidebar.
2. Read the sensitive-file warning, then select **Download JSON backup**.
3. Keep the downloaded file in an access-controlled location and delete it when it is no longer needed.

The versioned backup contains all supported business data and private history, including stored password hashes. Do not send it to support, share it, or commit it to source control. This is a complete backup download; it is not the legacy seed format and cannot be imported.

{{capture:admin-data-transfer-desktop|Full ADMIN application viewport showing the sensitive JSON backup warning and download action.}}

## Import a legacy seed file

1. Select **Data transfer** in the sidebar and choose an unversioned legacy JSON seed file.
2. Confirm **Merge**, then select **Preview merge**. Review the exact create, update, and unchanged counts; preview does not change application data.
3. Select **Import merge** to apply the validated file, or **Cancel** to dismiss the preview without starting an import.

Only the six legacy `users`, `pilots`, `models`, `batteries`, `airfields`, and `flights` arrays are supported. Records match by their stable file-local keys; matching records update in place, new records are created, and records missing from the file and existing history remain. The incoming manager, model-pilot, and flight-battery relationships replace those relationships. Use only a file from a trusted source: legacy user passwords are plaintext in the input and are hashed during import. The inclusive file limit is 64 MiB. Versioned backups, history import, and Replace are not supported. If your own account is changed by the import, sign in again when prompted.

## Manage account roles

1. Select **Users & access** in the sidebar.
2. Find an account in **Member accounts**.
3. Use its **ACCESS** selector to choose `ADMIN`, `PILOT`, or `VIEWER`.

The selected role is shown in the account table. `ADMIN` can manage all records, `PILOT` can manage records for pilots they manage, and `VIEWER` has read-only records with supported comment controls.

{{capture:admin-users-access-desktop|Full ADMIN application viewport with synthetic account rows and the role selector marked.}}

## Assign or remove a pilot manager

1. In **Users & access**, find a pilot under **Manager assignments**.
2. Choose an eligible member in **Add manager**.
3. Select the assign control beside the member selector.

The member appears in the pilot's assigned-manager list. To remove an assignment, use the remove control beside that manager. Pilot access is scoped to the pilots an administrator assigns.

{{capture:admin-manager-assignments-desktop|Full ADMIN application viewport with the synthetic pilot manager assignment marked.}}

## Manage shared airfields

1. Select **Airfields** in the sidebar.
2. Select **Add Airfield** and enter its name, latitude, and longitude, then save.
3. Open the airfield record and choose **Edit details** to update its name or coordinates.
4. Select **Save changes** and confirm the refreshed record values.

Airfields are shared locations available for flight records.

{{capture:admin-airfields-register-desktop|Administrator Airfields workspace showing the synthetic shared location in the register and the Add Airfield task control.}}

{{capture:admin-airfield-record-desktop|Full ADMIN application viewport with saved synthetic airfield details marked.}}
