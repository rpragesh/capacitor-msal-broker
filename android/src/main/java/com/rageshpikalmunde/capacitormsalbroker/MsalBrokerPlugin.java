package com.rageshpikalmunde.capacitormsalbroker;

import android.util.Log;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import com.microsoft.identity.client.AcquireTokenParameters;
import com.microsoft.identity.client.AcquireTokenSilentParameters;
import com.microsoft.identity.client.AuthenticationCallback;
import com.microsoft.identity.client.IAccount;
import com.microsoft.identity.client.IAuthenticationResult;
import com.microsoft.identity.client.IMultipleAccountPublicClientApplication;
import com.microsoft.identity.client.IPublicClientApplication;
import com.microsoft.identity.client.Prompt;
import com.microsoft.identity.client.PublicClientApplication;
import com.microsoft.identity.client.SilentAuthenticationCallback;
import com.microsoft.identity.client.exception.MsalClientException;
import com.microsoft.identity.client.exception.MsalException;
import com.microsoft.identity.client.exception.MsalUiRequiredException;

import com.microsoft.intune.mam.client.app.MAMComponents;
import com.microsoft.intune.mam.policy.MAMEnrollmentManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;

@CapacitorPlugin(name = "MsalBroker")
public class MsalBrokerPlugin extends Plugin {

    private static final String TAG = "MsalBroker";

    private IMultipleAccountPublicClientApplication msalApp;
    private List<String> defaultScopes = new ArrayList<>();

    // MARK: - Initialize

    @PluginMethod()
    public void initialize(PluginCall call) {
        String clientId = call.getString("clientId");
        if (clientId == null || clientId.isEmpty()) {
            call.reject("Missing required parameter: clientId");
            return;
        }

        String tenant = call.getString("tenant", "organizations");
        String authorityUrl = call.getString("authorityUrl",
                "https://login.microsoftonline.com/" + tenant);
        String redirectUri = call.getString("redirectUri");
        boolean brokerEnabled = call.getBoolean("brokerEnabled", true);

        JSArray scopesArray = call.getArray("scopes");
        if (scopesArray != null) {
            try {
                List<String> scopesList = scopesArray.toList();
                defaultScopes = new ArrayList<>();
                for (Object s : scopesList) {
                    defaultScopes.add(String.valueOf(s));
                }
            } catch (JSONException e) {
                defaultScopes = new ArrayList<>(Arrays.asList("openid", "profile", "email", "User.Read"));
            }
        } else {
            defaultScopes = new ArrayList<>(Arrays.asList("openid", "profile", "email", "User.Read"));
        }

        Log.d(TAG, "Initializing with clientId: " + clientId);
        Log.d(TAG, "Authority URL: " + authorityUrl);
        Log.d(TAG, "Redirect URI: " + redirectUri);
        Log.d(TAG, "Broker enabled: " + brokerEnabled);

        // Build MSAL config JSON programmatically
        try {
            JSONObject configJson = new JSONObject();
            configJson.put("client_id", clientId);
            if (redirectUri != null && !redirectUri.isEmpty()) {
                configJson.put("redirect_uri", redirectUri);
            }
            configJson.put("broker_redirect_uri_registered", brokerEnabled);
            configJson.put("account_mode", "MULTIPLE");

            // Use broker as authorization agent when broker is enabled,
            // avoids BrowserTabActivity conflicts with other apps on the device
            if (brokerEnabled) {
                configJson.put("authorization_user_agent", "DEFAULT");
            } else {
                configJson.put("authorization_user_agent", "WEBVIEW");
            }

            // Authorities
            JSONArray authorities = new JSONArray();
            JSONObject defaultAuthority = new JSONObject();
            defaultAuthority.put("type", "AAD");
            defaultAuthority.put("authority_url", authorityUrl);
            defaultAuthority.put("default", true);
            authorities.put(defaultAuthority);
            configJson.put("authorities", authorities);

            // Write config to a temporary file
            File configFile = new File(getContext().getCacheDir(), "msal_auth_config.json");
            FileWriter writer = new FileWriter(configFile);
            writer.write(configJson.toString());
            writer.flush();
            writer.close();

            Log.d(TAG, "Created MSAL config file at: " + configFile.getAbsolutePath());

            // Create the MSAL application
            PublicClientApplication.createMultipleAccountPublicClientApplication(
                    getContext(),
                    configFile,
                    new IPublicClientApplication.IMultipleAccountApplicationCreatedListener() {
                        @Override
                        public void onCreated(IMultipleAccountPublicClientApplication application) {
                            msalApp = application;
                            Log.d(TAG, "Initialized successfully");

                            // Clean up temp config file
                            configFile.delete();

                            JSObject result = new JSObject();
                            result.put("success", true);
                            call.resolve(result);
                        }

                        @Override
                        public void onError(MsalException exception) {
                            Log.e(TAG, "Initialization failed: " + exception.getMessage());
                            configFile.delete();
                            call.reject(
                                    "Failed to initialize MSAL: " + exception.getMessage(),
                                    "INIT_ERROR",
                                    exception
                            );
                        }
                    }
            );

        } catch (JSONException | IOException e) {
            Log.e(TAG, "Failed to create MSAL config: " + e.getMessage());
            call.reject("Failed to create MSAL config: " + e.getMessage(), "INIT_ERROR", e);
        }
    }

    // MARK: - Login (Interactive)

    @PluginMethod()
    public void login(PluginCall call) {
        if (msalApp == null) {
            call.reject("MSAL not initialized. Call initialize() first.");
            return;
        }

        if (getActivity() == null) {
            call.reject("No activity available for presenting login UI");
            return;
        }

        String loginHint = call.getString("loginHint");
        String promptValue = call.getString("prompt", "selectAccount");

        Log.d(TAG, "Starting interactive login");
        Log.d(TAG, "Scopes: " + defaultScopes.toString());

        Prompt prompt;
        switch (promptValue) {
            case "login":
                prompt = Prompt.LOGIN;
                break;
            case "consent":
                prompt = Prompt.CONSENT;
                break;
            case "none":
                prompt = Prompt.WHEN_REQUIRED;
                break;
            case "selectAccount":
            default:
                prompt = Prompt.SELECT_ACCOUNT;
                break;
        }

        AcquireTokenParameters.Builder builder = new AcquireTokenParameters.Builder()
                .startAuthorizationFromActivity(getActivity())
                .withScopes(defaultScopes)
                .withPrompt(prompt)
                .withCallback(new AuthenticationCallback() {
                    @Override
                    public void onSuccess(IAuthenticationResult authenticationResult) {
                        Log.d(TAG, "Login successful for user: " +
                                (authenticationResult.getAccount().getUsername() != null ?
                                        authenticationResult.getAccount().getUsername() : "unknown"));
                        call.resolve(authResultToJSObject(authenticationResult));
                    }

                    @Override
                    public void onError(MsalException exception) {
                        Log.e(TAG, "Login error: " + exception.getMessage());

                        if (exception instanceof MsalUiRequiredException) {
                            call.reject("Interaction required", "INTERACTION_REQUIRED", exception);
                        } else {
                            call.reject(
                                    "Login failed: " + exception.getMessage(),
                                    "LOGIN_ERROR",
                                    exception
                            );
                        }
                    }

                    @Override
                    public void onCancel() {
                        Log.d(TAG, "Login cancelled by user");
                        call.reject("User cancelled login", "USER_CANCELLED");
                    }
                });

        if (loginHint != null && !loginHint.isEmpty()) {
            builder.withLoginHint(loginHint);
            Log.d(TAG, "Login hint: " + loginHint);
        }

        msalApp.acquireToken(builder.build());
    }

    // MARK: - Acquire Token Silently

    @PluginMethod()
    public void acquireTokenSilently(PluginCall call) {
        if (msalApp == null) {
            call.reject("MSAL not initialized. Call initialize() first.");
            return;
        }

        String identifier = call.getString("identifier");
        if (identifier == null || identifier.isEmpty()) {
            call.reject("Missing required parameter: identifier");
            return;
        }

        boolean forceRefresh = call.getBoolean("forceRefresh", false);

        // Use custom scopes if provided, otherwise use default scopes from initialization
        List<String> requestScopes;
        JSArray scopesArray = call.getArray("scopes");
        if (scopesArray != null) {
            try {
                requestScopes = new ArrayList<>();
                List<String> parsed = scopesArray.toList();
                for (Object s : parsed) {
                    requestScopes.add(String.valueOf(s));
                }
            } catch (JSONException e) {
                requestScopes = defaultScopes;
            }
        } else {
            requestScopes = defaultScopes;
        }

        Log.d(TAG, "Attempting silent token acquisition for: " + identifier);
        Log.d(TAG, "Using scopes: " + requestScopes.toString());

        // Find account by identifier
        final List<String> finalRequestScopes = requestScopes;
        final boolean finalForceRefresh = forceRefresh;

        try {
            List<IAccount> accounts = msalApp.getAccounts();
            IAccount targetAccount = null;

            for (IAccount account : accounts) {
                if (identifier.equals(account.getId()) ||
                        identifier.equals(account.getUsername())) {
                    targetAccount = account;
                    break;
                }
            }

            if (targetAccount == null) {
                call.reject("Account not found for identifier: " + identifier, "ACCOUNT_NOT_FOUND");
                return;
            }

            String authority = targetAccount.getAuthority() != null ?
                    targetAccount.getAuthority() :
                    msalApp.getConfiguration().getDefaultAuthority().getAuthorityURL().toString();

            AcquireTokenSilentParameters silentParams = new AcquireTokenSilentParameters.Builder()
                    .withScopes(finalRequestScopes)
                    .forAccount(targetAccount)
                    .fromAuthority(authority)
                    .forceRefresh(finalForceRefresh)
                    .withCallback(new SilentAuthenticationCallback() {
                        @Override
                        public void onSuccess(IAuthenticationResult authenticationResult) {
                            Log.d(TAG, "Silent acquisition successful");
                            call.resolve(authResultToJSObject(authenticationResult));
                        }

                        @Override
                        public void onError(MsalException exception) {
                            Log.e(TAG, "Silent acquisition error: " + exception.getMessage());

                            if (exception instanceof MsalUiRequiredException) {
                                call.reject(
                                        "Interaction required - silent auth not possible",
                                        "INTERACTION_REQUIRED",
                                        exception
                                );
                            } else {
                                call.reject(
                                        "Silent token acquisition failed: " + exception.getMessage(),
                                        "SILENT_ERROR",
                                        exception
                                );
                            }
                        }
                    })
                    .build();

            msalApp.acquireTokenSilentAsync(silentParams);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            call.reject("Silent token acquisition interrupted", "SILENT_ERROR", e);
        } catch (MsalException e) {
            call.reject("Silent token acquisition failed: " + e.getMessage(), "SILENT_ERROR", e);
        }
    }

    // MARK: - Get Accounts

    @PluginMethod()
    public void getAccounts(PluginCall call) {
        if (msalApp == null) {
            call.reject("MSAL not initialized. Call initialize() first.");
            return;
        }

        try {
            List<IAccount> accounts = msalApp.getAccounts();
            JSArray accountsArray = new JSArray();

            for (IAccount account : accounts) {
                accountsArray.put(accountToJSObject(account));
            }

            Log.d(TAG, "Found " + accounts.size() + " account(s)");

            JSObject result = new JSObject();
            result.put("accounts", accountsArray);
            call.resolve(result);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            call.reject("Failed to get accounts", "GET_ACCOUNTS_ERROR", e);
        } catch (MsalException e) {
            Log.e(TAG, "Get accounts error: " + e.getMessage());
            call.reject("Failed to get accounts: " + e.getMessage(), "GET_ACCOUNTS_ERROR", e);
        }
    }

    // MARK: - Intune MAM Enrollment

    /**
     * Register the authenticated user for Intune MAM (App Protection Policies).
     * Call this after a successful login to enable Intune policy enforcement.
     */
    @PluginMethod()
    public void registerForMAM(PluginCall call) {
        String upn = call.getString("upn");
        String aadId = call.getString("aadId");
        String tenantId = call.getString("tenantId");
        String authority = call.getString("authority",
                "https://login.microsoftonline.com/organizations");

        if (upn == null || upn.isEmpty()) {
            call.reject("Missing required parameter: upn (User Principal Name)");
            return;
        }
        if (aadId == null || aadId.isEmpty()) {
            call.reject("Missing required parameter: aadId (Azure AD Object ID)");
            return;
        }
        if (tenantId == null || tenantId.isEmpty()) {
            call.reject("Missing required parameter: tenantId");
            return;
        }

        Log.i(TAG, "Registering account for MAM: " + upn);

        MAMEnrollmentManager enrollmentManager = MAMComponents.get(MAMEnrollmentManager.class);
        if (enrollmentManager != null) {
            enrollmentManager.registerAccountForMAM(upn, aadId, tenantId, authority);
            JSObject result = new JSObject();
            result.put("success", true);
            call.resolve(result);
        } else {
            Log.e(TAG, "MAMEnrollmentManager not available");
            call.reject("MAM enrollment manager not available", "MAM_NOT_AVAILABLE");
        }
    }

    /**
     * Unregister the user from Intune MAM (removes app protection policies).
     * Call this on logout.
     */
    @PluginMethod()
    public void unregisterFromMAM(PluginCall call) {
        String upn = call.getString("upn");
        if (upn == null || upn.isEmpty()) {
            call.reject("Missing required parameter: upn (User Principal Name)");
            return;
        }

        unregisterFromMAMInternal(upn);

        JSObject result = new JSObject();
        result.put("success", true);
        call.resolve(result);
    }

    // Internal helper for MAM unregistration (used by logout)
    private void unregisterFromMAMInternal(String upn) {
        MAMEnrollmentManager enrollmentManager = MAMComponents.get(MAMEnrollmentManager.class);
        if (enrollmentManager != null) {
            Log.i(TAG, "Unregistering account from MAM: " + upn);
            enrollmentManager.unregisterAccountForMAM(upn);
        } else {
            Log.w(TAG, "MAMEnrollmentManager not available for unregistration");
        }
    }

    // MARK: - Logout

    @PluginMethod()
    public void logout(PluginCall call) {
        if (msalApp == null) {
            call.reject("MSAL not initialized. Call initialize() first.");
            return;
        }

        try {
            List<IAccount> accounts = msalApp.getAccounts();

            if (accounts.isEmpty()) {
                Log.d(TAG, "No accounts to sign out");
                JSObject result = new JSObject();
                result.put("success", true);
                call.resolve(result);
                return;
            }

            // Track removal completion
            final int[] remaining = {accounts.size()};
            final boolean[] hasError = {false};

            for (IAccount account : accounts) {
                // Unregister from MAM before removing account
                String upn = account.getUsername();
                if (upn != null && !upn.isEmpty()) {
                    unregisterFromMAMInternal(upn);
                }

                msalApp.removeAccount(account,
                        new IMultipleAccountPublicClientApplication.RemoveAccountCallback() {
                            @Override
                            public void onRemoved() {
                                Log.d(TAG, "Removed account: " +
                                        (account.getUsername() != null ? account.getUsername() : "unknown"));
                                synchronized (remaining) {
                                    remaining[0]--;
                                    if (remaining[0] == 0 && !hasError[0]) {
                                        Log.d(TAG, "Logout successful");
                                        JSObject result = new JSObject();
                                        result.put("success", true);
                                        call.resolve(result);
                                    }
                                }
                            }

                            @Override
                            public void onError(MsalException exception) {
                                Log.e(TAG, "Logout error: " + exception.getMessage());
                                synchronized (remaining) {
                                    if (!hasError[0]) {
                                        hasError[0] = true;
                                        call.reject(
                                                "Logout failed: " + exception.getMessage(),
                                                "LOGOUT_ERROR",
                                                exception
                                        );
                                    }
                                }
                            }
                        }
                );
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            call.reject("Logout failed", "LOGOUT_ERROR", e);
        } catch (MsalException e) {
            Log.e(TAG, "Logout error: " + e.getMessage());
            call.reject("Logout failed: " + e.getMessage(), "LOGOUT_ERROR", e);
        }
    }

    // MARK: - Helper Methods

    private JSObject authResultToJSObject(IAuthenticationResult result) {
        JSObject ret = new JSObject();

        ret.put("accessToken", result.getAccessToken() != null ? result.getAccessToken() : "");

        // Get ID token from the account's claims if available
        IAccount account = result.getAccount();
        String idToken = "";
        if (account.getClaims() != null) {
            // The raw ID token is not directly exposed in MSAL Android;
            // provide empty string for consistency with iOS
            Object idTokenClaim = account.getClaims().get("id_token");
            if (idTokenClaim != null) {
                idToken = String.valueOf(idTokenClaim);
            }
        }
        ret.put("idToken", idToken);

        // ExpiresOn as Unix timestamp in seconds (matching iOS behavior)
        Date expiresOn = result.getExpiresOn();
        ret.put("expiresOn", expiresOn != null ? expiresOn.getTime() / 1000 : 0);

        // Scopes
        String[] scopesArr = result.getScope();
        JSArray scopesJsArray = new JSArray();
        if (scopesArr != null) {
            for (String scope : scopesArr) {
                scopesJsArray.put(scope);
            }
        }
        ret.put("scopes", scopesJsArray);

        // Authority
        ret.put("authority", result.getAccount().getAuthority() != null ?
                result.getAccount().getAuthority() : "");

        // UniqueId — use tenant ID
        ret.put("uniqueId", result.getTenantId() != null ? result.getTenantId() : "");

        // Account
        ret.put("account", accountToJSObject(result.getAccount()));

        return ret;
    }

    private JSObject accountToJSObject(IAccount account) {
        JSObject ret = new JSObject();

        ret.put("username", account.getUsername() != null ? account.getUsername() : "");
        ret.put("identifier", account.getId() != null ? account.getId() : "");

        // IAccount doesn't have getEnvironment(); extract host from authority URL instead
        String environment = "";
        try {
            String authority = account.getAuthority();
            if (authority != null && !authority.isEmpty()) {
                java.net.URI uri = new java.net.URI(authority);
                environment = uri.getHost() != null ? uri.getHost() : "";
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not parse environment from authority: " + e.getMessage());
        }
        ret.put("environment", environment);
        ret.put("homeAccountId", account.getId() != null ? account.getId() : "");
        ret.put("isSSOAccount", false); // Not directly available on Android

        // Include claims if available
        Map<String, ?> claims = account.getClaims();
        if (claims != null) {
            JSObject claimsObject = new JSObject();
            for (Map.Entry<String, ?> entry : claims.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof String) {
                    claimsObject.put(entry.getKey(), (String) value);
                } else if (value instanceof Number) {
                    claimsObject.put(entry.getKey(), ((Number) value).doubleValue());
                } else if (value instanceof Boolean) {
                    claimsObject.put(entry.getKey(), (boolean) value);
                } else if (value != null) {
                    claimsObject.put(entry.getKey(), String.valueOf(value));
                }
            }
            ret.put("idTokenClaims", claimsObject);
        }

        return ret;
    }
}
