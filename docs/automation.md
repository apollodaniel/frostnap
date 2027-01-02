# Automation apps

Tasker, MacroDroid, Automate and other apps can choose one of your profiles, or leave it, and read whether one is chosen. Nothing is accepted until you allow it.

## Allow an app

1. In Frostnap, open **Settings**, then **Automation apps**.
2. Turn on **Accept requests**.
3. Tap **Allow an app**, choose it, and confirm.
4. Under **Identifiers of the profiles**, tap a profile to copy its identifier. In the examples below, put it where `ID` is.

**Remove** takes the permission back at once. If an app is replaced by another one with the same name and a different signature, it is refused until you allow it again.

An allowed app can start your profiles at any time. If it runs requests that it receives from other apps, those can reach your profiles too.

## What can be asked

| Action | What it does |
|---|---|
| `freeze` | Chooses the profile, in place of the one before. Only what is different between them changes. The app on the screen and the ones that play audio are left alone |
| `unfreeze` | Leaves the profile, and unfreezes what it froze |
| `state` | Changes nothing, and tells whether the profile is active |
| `update` | Shows the notification that opens the update window. It takes no identifier. Android does not let an app open a store from the background, so the window opens with a tap |

The address has the action and the identifier of the profile:

```text
content://io.github.apollodaniel.frostnap.automation/freeze/ID
```

For `update`, the address ends there: `content://io.github.apollodaniel.frostnap.automation/update`.

Profiles are the only thing that can be named. There is no way to ask about an app, or for a list of anything.

## Tasker

Use the **SQL Query** action. It works with the screen off and gives the answer back.

- **Mode**: URI Formatted
- **File**: the address, such as `content://io.github.apollodaniel.frostnap.automation/freeze/ID`
- **Columns**: `result`
- **Variable Array**: `%frostnap`

`%frostnap1` is then `ok`, or one of the words below.

## Automate

Use the **Content provider call** block. It works with the screen off and gives the answer back.

- **Provider authority**: `io.github.apollodaniel.frostnap.automation`
- **Call method**: `freeze`, `unfreeze`, `state` or `update`
- **Call argument**: `ID`, or nothing for `update`
- **Result**: a variable. It receives a dictionary with `result`, `state` and `failed`

## MacroDroid

Use the **Send Intent** action.

- **Target**: Activity
- **Package**: `io.github.apollodaniel.frostnap`
- **Class name**: `io.github.apollodaniel.frostnap.automation.AutomationActivity`
- **Data**: the address, such as `content://io.github.apollodaniel.frostnap.automation/freeze/ID`

To use the answer, add an **Intent Received** trigger with the action `io.github.apollodaniel.frostnap.action.RESULT`. The extras are `action`, `profile`, `result`, `state` and `failed`.

Android limits which apps can open an activity from the background. MacroDroid needs the permission to display over other apps for that.

## The answer

| `result` | Meaning |
|---|---|
| `ok` | Done. While the update window is open, a profile that was asked to freeze becomes active, and its apps freeze when the window closes |
| `partial` | The profile changed, but some of its apps did not. `failed` says how many |
| `refused` | The app is not allowed, or requests are turned off |
| `bad_request` | The action does not exist, or something is missing in the address |
| `unknown_profile` | No profile has this identifier |
| `busy` | Another change is on its way. Ask again in a few seconds. For `update`, the window is already open |
| `not_ready` | The access is not ready, or Android did not say which apps are in use. For `update`, there is no store, or Frostnap may not show notifications. Nothing changed |

`state` is `frozen` while the profile is active, and `free` when it is not. It is empty when there is no profile to speak of.

An app that is not allowed gets `refused` to everything. Through the activity, it gets no answer at all.

## In your own app

The names never change. This works on every version that Frostnap supports:

```kotlin
val answer = contentResolver.call("io.github.apollodaniel.frostnap.automation", "freeze", id, null)
val result = answer?.getString("result")
```

The manifest has to say that your app talks to this one:

```xml
<queries>
    <package android:name="io.github.apollodaniel.frostnap" />
</queries>
```

Call it outside of the main thread: freezing many apps takes a while.
