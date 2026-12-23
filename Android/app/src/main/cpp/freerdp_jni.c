#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>
#include <android/log.h>
#include <android/bitmap.h>

#include <winpr/synch.h>
#include <freerdp/freerdp.h>
#include <freerdp/client.h>
#include <freerdp/client/cmdline.h>
#include <freerdp/client/cliprdr.h>
#include <freerdp/client/disp.h>
#include <freerdp/client/rdpgfx.h>
#include <freerdp/channels/cliprdr.h>
#include <freerdp/channels/disp.h>
#include <freerdp/channels/rdpgfx.h>
#include <winpr/clipboard.h>
#include <freerdp/event.h>
#include <freerdp/gdi/gdi.h>
#include <freerdp/gdi/gfx.h>
#include <freerdp/input.h>
#include <freerdp/error.h>
#include <freerdp/settings.h>
#include <openssl/provider.h>

extern OSSL_provider_init_fn ossl_legacy_provider_init;
static pthread_mutex_t g_ossl_lock = PTHREAD_MUTEX_INITIALIZER;
static BOOL g_ossl_providers_ready = FALSE;

#define LOG_TAG "FreeRdpJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static void ensure_openssl_legacy_provider(void) {
    pthread_mutex_lock(&g_ossl_lock);
    if (!g_ossl_providers_ready) {
        g_ossl_providers_ready = TRUE;
        int added = OSSL_PROVIDER_add_builtin(NULL, "legacy", ossl_legacy_provider_init);
        OSSL_PROVIDER* legacy = OSSL_PROVIDER_load(NULL, "legacy");
        OSSL_PROVIDER* def = OSSL_PROVIDER_load(NULL, "default");
        LOGI("OpenSSL providers: legacy_builtin=%d legacy=%s default=%s",
             added, legacy ? "loaded" : "FAILED", def ? "loaded" : "FAILED");
    }
    pthread_mutex_unlock(&g_ossl_lock);
}

static JavaVM* g_vm = NULL;

static JNIEnv* attach_env(BOOL* didAttach) {
    *didAttach = FALSE;
    if (!g_vm) return NULL;
    JNIEnv* env = NULL;
    jint res = (*g_vm)->GetEnv(g_vm, (void**)&env, JNI_VERSION_1_6);
    if (res == JNI_OK) return env;
    if (res == JNI_EDETACHED) {
        if ((*g_vm)->AttachCurrentThread(g_vm, &env, NULL) == JNI_OK) {
            *didAttach = TRUE;
            return env;
        }
    }
    return NULL;
}

static void detach_env(BOOL didAttach) {
    if (didAttach && g_vm) {
        (*g_vm)->DetachCurrentThread(g_vm);
    }
}

typedef struct {
    rdpClientContext common;
    jobject callbackRef;
    jmethodID onFrameUpdatedMid;
    jmethodID onDesktopResizeMid;
    jmethodID onVerifyCertMid;
    jmethodID onClipboardTextMid;
    jmethodID onDisconnectedMid;
    pthread_mutex_t fbLock;
    pthread_mutex_t clipLock;
    pthread_mutex_t inputLock;
    volatile BOOL stopRequested;
    BOOL connected;
    BOOL fullCopyPending;
    INT32 dirtyLeft;
    INT32 dirtyTop;
    INT32 dirtyRight;
    INT32 dirtyBottom;
    DispClientContext* disp;
    CliprdrClientContext* cliprdr;
    BOOL clipReady;
    BYTE* localClipUtf16;
    UINT32 localClipLen;
} CasterClientContext;

#define CASTER_MAX_CLIP_BYTES (1024u * 1024u)

static UINT caster_cliprdr_send_format_list(CliprdrClientContext* cliprdr) {
    if (!cliprdr || !cliprdr->ClientFormatList) return ERROR_INTERNAL_ERROR;
    CLIPRDR_FORMAT format;
    memset(&format, 0, sizeof(format));
    format.formatId = CF_UNICODETEXT;
    CLIPRDR_FORMAT_LIST list;
    memset(&list, 0, sizeof(list));
    list.common.msgType = CB_FORMAT_LIST;
    list.numFormats = 1;
    list.formats = &format;
    return cliprdr->ClientFormatList(cliprdr, &list);
}

static UINT caster_cliprdr_monitor_ready(CliprdrClientContext* cliprdr, const CLIPRDR_MONITOR_READY* monitorReady) {
    (void)monitorReady;
    CasterClientContext* cctx = cliprdr ? (CasterClientContext*)cliprdr->custom : NULL;
    if (!cctx) return CHANNEL_RC_OK;

    CLIPRDR_GENERAL_CAPABILITY_SET genCap;
    memset(&genCap, 0, sizeof(genCap));
    genCap.capabilitySetType = CB_CAPSTYPE_GENERAL;
    genCap.capabilitySetLength = CB_CAPSTYPE_GENERAL_LEN;
    genCap.version = CB_CAPS_VERSION_2;
    genCap.generalFlags = CB_USE_LONG_FORMAT_NAMES;

    CLIPRDR_CAPABILITIES caps;
    memset(&caps, 0, sizeof(caps));
    caps.cCapabilitiesSets = 1;
    caps.capabilitySets = (CLIPRDR_CAPABILITY_SET*)&genCap;
    if (cliprdr->ClientCapabilities) {
        UINT rc = cliprdr->ClientCapabilities(cliprdr, &caps);
        if (rc != CHANNEL_RC_OK) return rc;
    }

    pthread_mutex_lock(&cctx->clipLock);
    cctx->clipReady = TRUE;
    BOOL hasLocal = (cctx->localClipUtf16 != NULL && cctx->localClipLen >= 2);
    pthread_mutex_unlock(&cctx->clipLock);

    if (hasLocal) {
        return caster_cliprdr_send_format_list(cliprdr);
    }
    return CHANNEL_RC_OK;
}

static UINT caster_cliprdr_server_capabilities(CliprdrClientContext* cliprdr, const CLIPRDR_CAPABILITIES* caps) {
    (void)cliprdr;
    (void)caps;
    return CHANNEL_RC_OK;
}

static UINT caster_cliprdr_server_format_list(CliprdrClientContext* cliprdr, const CLIPRDR_FORMAT_LIST* list) {
    if (!cliprdr || !list) return CHANNEL_RC_OK;
    BOOL hasUnicode = FALSE;
    for (UINT32 i = 0; i < list->numFormats; i++) {
        if (list->formats[i].formatId == CF_UNICODETEXT) {
            hasUnicode = TRUE;
            break;
        }
    }
    CLIPRDR_FORMAT_LIST_RESPONSE resp;
    memset(&resp, 0, sizeof(resp));
    resp.common.msgType = CB_FORMAT_LIST_RESPONSE;
    resp.common.msgFlags = CB_RESPONSE_OK;
    if (cliprdr->ClientFormatListResponse) {
        UINT rc = cliprdr->ClientFormatListResponse(cliprdr, &resp);
        if (rc != CHANNEL_RC_OK) return rc;
    }
    if (hasUnicode && cliprdr->ClientFormatDataRequest) {
        CLIPRDR_FORMAT_DATA_REQUEST req;
        memset(&req, 0, sizeof(req));
        req.common.msgType = CB_FORMAT_DATA_REQUEST;
        req.requestedFormatId = CF_UNICODETEXT;
        return cliprdr->ClientFormatDataRequest(cliprdr, &req);
    }
    return CHANNEL_RC_OK;
}

static UINT caster_cliprdr_server_format_list_response(CliprdrClientContext* cliprdr, const CLIPRDR_FORMAT_LIST_RESPONSE* resp) {
    (void)cliprdr;
    (void)resp;
    return CHANNEL_RC_OK;
}

static UINT caster_cliprdr_server_format_data_request(CliprdrClientContext* cliprdr, const CLIPRDR_FORMAT_DATA_REQUEST* req) {
    CasterClientContext* cctx = cliprdr ? (CasterClientContext*)cliprdr->custom : NULL;
    if (!cctx || !req || !cliprdr->ClientFormatDataResponse) return CHANNEL_RC_OK;

    CLIPRDR_FORMAT_DATA_RESPONSE resp;
    memset(&resp, 0, sizeof(resp));
    resp.common.msgType = CB_FORMAT_DATA_RESPONSE;

    BYTE* copy = NULL;
    UINT32 copyLen = 0;
    if (req->requestedFormatId == CF_UNICODETEXT) {
        pthread_mutex_lock(&cctx->clipLock);
        if (cctx->localClipUtf16 && cctx->localClipLen >= 2) {
            copy = (BYTE*)malloc(cctx->localClipLen);
            if (copy) {
                memcpy(copy, cctx->localClipUtf16, cctx->localClipLen);
                copyLen = cctx->localClipLen;
            }
        }
        pthread_mutex_unlock(&cctx->clipLock);
    }

    if (copy) {
        resp.common.msgFlags = CB_RESPONSE_OK;
        resp.common.dataLen = copyLen;
        resp.requestedFormatData = copy;
    } else {
        resp.common.msgFlags = CB_RESPONSE_FAIL;
        resp.common.dataLen = 0;
        resp.requestedFormatData = NULL;
    }

    UINT rc = cliprdr->ClientFormatDataResponse(cliprdr, &resp);
    free(copy);
    return rc;
}

static UINT caster_cliprdr_server_format_data_response(CliprdrClientContext* cliprdr, const CLIPRDR_FORMAT_DATA_RESPONSE* resp) {
    CasterClientContext* cctx = cliprdr ? (CasterClientContext*)cliprdr->custom : NULL;
    if (!cctx || !resp) return CHANNEL_RC_OK;
    if (!(resp->common.msgFlags & CB_RESPONSE_OK) || !resp->requestedFormatData) return CHANNEL_RC_OK;
    if (resp->common.dataLen < 2 || resp->common.dataLen > CASTER_MAX_CLIP_BYTES) return CHANNEL_RC_OK;
    if (!cctx->callbackRef || !cctx->onClipboardTextMid) return CHANNEL_RC_OK;

    UINT32 chars = resp->common.dataLen / 2;
    const jchar* src = (const jchar*)resp->requestedFormatData;
    while (chars > 0 && src[chars - 1] == 0) chars--;
    if (chars == 0) return CHANNEL_RC_OK;

    BOOL didAttach = FALSE;
    JNIEnv* env = attach_env(&didAttach);
    if (env) {
        jstring jtext = (*env)->NewString(env, src, (jsize)chars);
        if (jtext) {
            (*env)->CallVoidMethod(env, cctx->callbackRef, cctx->onClipboardTextMid, jtext);
            if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
            (*env)->DeleteLocalRef(env, jtext);
        }
    }
    detach_env(didAttach);
    return CHANNEL_RC_OK;
}

static void reset_dirty(CasterClientContext* cctx) {
    cctx->dirtyLeft = 0x7FFFFFFF;
    cctx->dirtyTop = 0x7FFFFFFF;
    cctx->dirtyRight = 0;
    cctx->dirtyBottom = 0;
}

static void on_channel_connected(void* context, const ChannelConnectedEventArgs* e) {
    CasterClientContext* cctx = (CasterClientContext*)context;
    if (!cctx || !e || !e->name) return;
    if (strcmp(e->name, RDPGFX_DVC_CHANNEL_NAME) == 0) {
        rdpGdi* gdi = cctx->common.context.gdi;
        if (gdi) {
            gdi_graphics_pipeline_init(gdi, (RdpgfxClientContext*)e->pInterface);
        }
        return;
    }
    if (strcmp(e->name, DISP_DVC_CHANNEL_NAME) == 0) {
        cctx->disp = (DispClientContext*)e->pInterface;
        return;
    }
    if (strcmp(e->name, CLIPRDR_SVC_CHANNEL_NAME) == 0) {
        CliprdrClientContext* clip = (CliprdrClientContext*)e->pInterface;
        if (clip) {
            clip->custom = cctx;
            clip->MonitorReady = caster_cliprdr_monitor_ready;
            clip->ServerCapabilities = caster_cliprdr_server_capabilities;
            clip->ServerFormatList = caster_cliprdr_server_format_list;
            clip->ServerFormatListResponse = caster_cliprdr_server_format_list_response;
            clip->ServerFormatDataRequest = caster_cliprdr_server_format_data_request;
            clip->ServerFormatDataResponse = caster_cliprdr_server_format_data_response;
            pthread_mutex_lock(&cctx->clipLock);
            cctx->cliprdr = clip;
            cctx->clipReady = FALSE;
            pthread_mutex_unlock(&cctx->clipLock);
        }
        return;
    }
    freerdp_client_OnChannelConnectedEventHandler(context, e);
}

static void on_channel_disconnected(void* context, const ChannelDisconnectedEventArgs* e) {
    CasterClientContext* cctx = (CasterClientContext*)context;
    if (!cctx || !e || !e->name) return;
    if (strcmp(e->name, RDPGFX_DVC_CHANNEL_NAME) == 0) {
        rdpGdi* gdi = cctx->common.context.gdi;
        if (gdi) {
            gdi_graphics_pipeline_uninit(gdi, (RdpgfxClientContext*)e->pInterface);
        }
        return;
    }
    if (strcmp(e->name, DISP_DVC_CHANNEL_NAME) == 0) {
        cctx->disp = NULL;
        return;
    }
    if (strcmp(e->name, CLIPRDR_SVC_CHANNEL_NAME) == 0) {
        pthread_mutex_lock(&cctx->clipLock);
        if (cctx->cliprdr) cctx->cliprdr->custom = NULL;
        cctx->cliprdr = NULL;
        cctx->clipReady = FALSE;
        pthread_mutex_unlock(&cctx->clipLock);
        return;
    }
    freerdp_client_OnChannelDisconnectedEventHandler(context, e);
}

static BOOL caster_end_paint(rdpContext* context) {
    CasterClientContext* cctx = (CasterClientContext*)context;
    if (!cctx || !context->gdi || !context->gdi->primary || !context->gdi->primary->hdc) {
        return TRUE;
    }
    HGDI_WND hwnd = context->gdi->primary->hdc->hwnd;
    if (!hwnd || !hwnd->invalid || hwnd->invalid->null) {
        return TRUE;
    }
    INT32 x = hwnd->invalid->x;
    INT32 y = hwnd->invalid->y;
    INT32 w = hwnd->invalid->w;
    INT32 h = hwnd->invalid->h;
    if (w <= 0 || h <= 0) return TRUE;

    pthread_mutex_lock(&cctx->fbLock);
    if (x < cctx->dirtyLeft) cctx->dirtyLeft = x;
    if (y < cctx->dirtyTop) cctx->dirtyTop = y;
    if (x + w > cctx->dirtyRight) cctx->dirtyRight = x + w;
    if (y + h > cctx->dirtyBottom) cctx->dirtyBottom = y + h;
    pthread_mutex_unlock(&cctx->fbLock);

    hwnd->invalid->null = TRUE;

    if (cctx->callbackRef && cctx->onFrameUpdatedMid) {
        BOOL didAttach = FALSE;
        JNIEnv* env = attach_env(&didAttach);
        if (env) {
            (*env)->CallVoidMethod(env, cctx->callbackRef, cctx->onFrameUpdatedMid,
                                   (jint)x, (jint)y, (jint)w, (jint)h);
            if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        }
        detach_env(didAttach);
    }
    return TRUE;
}

static BOOL caster_desktop_resize(rdpContext* context) {
    CasterClientContext* cctx = (CasterClientContext*)context;
    if (!cctx || !context->gdi || !context->settings) return TRUE;
    UINT32 w = freerdp_settings_get_uint32(context->settings, FreeRDP_DesktopWidth);
    UINT32 h = freerdp_settings_get_uint32(context->settings, FreeRDP_DesktopHeight);

    pthread_mutex_lock(&cctx->fbLock);
    BOOL ok = gdi_resize(context->gdi, w, h);
    cctx->fullCopyPending = TRUE;
    reset_dirty(cctx);
    pthread_mutex_unlock(&cctx->fbLock);

    if (ok && cctx->callbackRef && cctx->onDesktopResizeMid) {
        BOOL didAttach = FALSE;
        JNIEnv* env = attach_env(&didAttach);
        if (env) {
            (*env)->CallVoidMethod(env, cctx->callbackRef, cctx->onDesktopResizeMid, (jint)w, (jint)h);
            if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        }
        detach_env(didAttach);
    }
    return ok;
}

static DWORD caster_verify_cert_ex(
    freerdp* instance, const char* host, UINT16 port,
    const char* common_name, const char* subject,
    const char* issuer, const char* fingerprint, DWORD flags
) {
    (void)flags;
    CasterClientContext* cctx = (CasterClientContext*)instance->context;
    if (!cctx || !cctx->callbackRef || !cctx->onVerifyCertMid) return 0;
    BOOL didAttach = FALSE;
    JNIEnv* env = attach_env(&didAttach);
    DWORD result = 0;
    if (env) {
        jstring jhost = (*env)->NewStringUTF(env, host ? host : "");
        jstring jcn = (*env)->NewStringUTF(env, common_name ? common_name : "");
        jstring jsubj = (*env)->NewStringUTF(env, subject ? subject : "");
        jstring jiss = (*env)->NewStringUTF(env, issuer ? issuer : "");
        jstring jfp = (*env)->NewStringUTF(env, fingerprint ? fingerprint : "");
        jstring jold = (*env)->NewStringUTF(env, "");
        result = (DWORD)(*env)->CallIntMethod(
            env, cctx->callbackRef, cctx->onVerifyCertMid,
            jhost, (jint)port, jcn, jsubj, jiss, jfp, JNI_FALSE, jold
        );
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
            result = 0;
        }
        (*env)->DeleteLocalRef(env, jhost);
        (*env)->DeleteLocalRef(env, jcn);
        (*env)->DeleteLocalRef(env, jsubj);
        (*env)->DeleteLocalRef(env, jiss);
        (*env)->DeleteLocalRef(env, jfp);
        (*env)->DeleteLocalRef(env, jold);
    }
    detach_env(didAttach);
    return result;
}

static DWORD caster_verify_changed_cert_ex(
    freerdp* instance, const char* host, UINT16 port,
    const char* common_name, const char* subject,
    const char* issuer, const char* new_fingerprint,
    const char* old_subject, const char* old_issuer,
    const char* old_fingerprint, DWORD flags
) {
    (void)old_subject;
    (void)old_issuer;
    (void)flags;
    CasterClientContext* cctx = (CasterClientContext*)instance->context;
    if (!cctx || !cctx->callbackRef || !cctx->onVerifyCertMid) return 0;
    BOOL didAttach = FALSE;
    JNIEnv* env = attach_env(&didAttach);
    DWORD result = 0;
    if (env) {
        jstring jhost = (*env)->NewStringUTF(env, host ? host : "");
        jstring jcn = (*env)->NewStringUTF(env, common_name ? common_name : "");
        jstring jsubj = (*env)->NewStringUTF(env, subject ? subject : "");
        jstring jiss = (*env)->NewStringUTF(env, issuer ? issuer : "");
        jstring jfp = (*env)->NewStringUTF(env, new_fingerprint ? new_fingerprint : "");
        jstring jold = (*env)->NewStringUTF(env, old_fingerprint ? old_fingerprint : "");
        result = (DWORD)(*env)->CallIntMethod(
            env, cctx->callbackRef, cctx->onVerifyCertMid,
            jhost, (jint)port, jcn, jsubj, jiss, jfp, JNI_TRUE, jold
        );
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
            result = 0;
        }
        (*env)->DeleteLocalRef(env, jhost);
        (*env)->DeleteLocalRef(env, jcn);
        (*env)->DeleteLocalRef(env, jsubj);
        (*env)->DeleteLocalRef(env, jiss);
        (*env)->DeleteLocalRef(env, jfp);
        (*env)->DeleteLocalRef(env, jold);
    }
    detach_env(didAttach);
    return result;
}

static BOOL caster_pre_connect(freerdp* instance) {
    if (!instance || !instance->context || !instance->context->settings) return FALSE;
    rdpSettings* settings = instance->context->settings;

    freerdp_settings_set_uint32(settings, FreeRDP_ColorDepth, 32);
    freerdp_settings_set_bool(settings, FreeRDP_FastPathOutput, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_FastPathInput, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_CompressionEnabled, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_BitmapCacheEnabled, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_NetworkAutoDetect, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_RemoteFxCodec, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_NSCodec, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_SupportGraphicsPipeline, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_SupportDisplayControl, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_DynamicResolutionUpdate, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_AudioPlayback, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_AudioCapture, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_RedirectClipboard, TRUE);
    freerdp_settings_set_bool(settings, FreeRDP_AutoReconnectionEnabled, TRUE);
    freerdp_settings_set_uint32(settings, FreeRDP_AutoReconnectMaxRetries, 5);
    freerdp_settings_set_bool(settings, FreeRDP_IgnoreCertificate, FALSE);

    PubSub_SubscribeChannelConnected(instance->context->pubSub, on_channel_connected);
    PubSub_SubscribeChannelDisconnected(instance->context->pubSub, on_channel_disconnected);

    if (!freerdp_client_load_addins(instance->context->channels, settings)) {
        LOGI("Some FreeRDP addins failed to load; continuing");
    }
    return TRUE;
}

static BOOL caster_post_connect(freerdp* instance) {
    CasterClientContext* cctx = (CasterClientContext*)instance->context;
    if (!gdi_init(instance, PIXEL_FORMAT_RGBA32)) {
        LOGE("gdi_init failed");
        return FALSE;
    }
    instance->context->update->EndPaint = caster_end_paint;
    instance->context->update->DesktopResize = caster_desktop_resize;

    pthread_mutex_lock(&cctx->fbLock);
    cctx->fullCopyPending = TRUE;
    cctx->connected = TRUE;
    reset_dirty(cctx);
    pthread_mutex_unlock(&cctx->fbLock);
    return TRUE;
}

static void caster_post_disconnect(freerdp* instance) {
    if (!instance || !instance->context) return;
    CasterClientContext* cctx = (CasterClientContext*)instance->context;
    pthread_mutex_lock(&cctx->fbLock);
    cctx->connected = FALSE;
    cctx->disp = NULL;
    gdi_free(instance);
    pthread_mutex_unlock(&cctx->fbLock);
}

static BOOL caster_client_new(freerdp* instance, rdpContext* context) {
    CasterClientContext* cctx = (CasterClientContext*)context;
    pthread_mutex_init(&cctx->fbLock, NULL);
    pthread_mutex_init(&cctx->clipLock, NULL);
    pthread_mutex_init(&cctx->inputLock, NULL);
    cctx->cliprdr = NULL;
    cctx->clipReady = FALSE;
    cctx->localClipUtf16 = NULL;
    cctx->localClipLen = 0;
    reset_dirty(cctx);
    instance->PreConnect = caster_pre_connect;
    instance->PostConnect = caster_post_connect;
    instance->PostDisconnect = caster_post_disconnect;
    instance->VerifyCertificateEx = caster_verify_cert_ex;
    instance->VerifyChangedCertificateEx = caster_verify_changed_cert_ex;
    return TRUE;
}

static void caster_client_free(freerdp* instance, rdpContext* context) {
    (void)instance;
    CasterClientContext* cctx = (CasterClientContext*)context;
    if (cctx) {
        pthread_mutex_lock(&cctx->clipLock);
        free(cctx->localClipUtf16);
        cctx->localClipUtf16 = NULL;
        cctx->localClipLen = 0;
        cctx->cliprdr = NULL;
        cctx->clipReady = FALSE;
        pthread_mutex_unlock(&cctx->clipLock);
        pthread_mutex_destroy(&cctx->inputLock);
        pthread_mutex_destroy(&cctx->clipLock);
        pthread_mutex_destroy(&cctx->fbLock);
    }
}

static BOOL caster_global_init(void) { return TRUE; }
static void caster_global_uninit(void) {}
static int caster_client_start(rdpContext* context) { (void)context; return 0; }
static int caster_client_stop(rdpContext* context) { (void)context; return 0; }

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeSetHomeDir(JNIEnv* env, jobject thiz, jstring jpath) {
    (void)thiz;
    if (!jpath) return;
    const char* path = (*env)->GetStringUTFChars(env, jpath, NULL);
    if (path && path[0]) {
        if (setenv("HOME", path, 1) != 0) {
            LOGE("setenv(HOME=%s) failed", path);
        } else {
            LOGI("HOME set to %s", path);
        }
    }
    if (path) (*env)->ReleaseStringUTFChars(env, jpath, path);
}

JNIEXPORT jlong JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeCreate(JNIEnv* env, jobject thiz, jobject callback) {
    (void)thiz;
    if (!g_vm) {
        (*env)->GetJavaVM(env, &g_vm);
    }
    ensure_openssl_legacy_provider();
    RDP_CLIENT_ENTRY_POINTS entryPoints;
    memset(&entryPoints, 0, sizeof(entryPoints));
    entryPoints.Size = sizeof(RDP_CLIENT_ENTRY_POINTS_V1);
    entryPoints.Version = RDP_CLIENT_INTERFACE_VERSION;
    entryPoints.ContextSize = sizeof(CasterClientContext);
    entryPoints.GlobalInit = caster_global_init;
    entryPoints.GlobalUninit = caster_global_uninit;
    entryPoints.ClientNew = caster_client_new;
    entryPoints.ClientFree = caster_client_free;
    entryPoints.ClientStart = caster_client_start;
    entryPoints.ClientStop = caster_client_stop;

    rdpContext* ctx = freerdp_client_context_new(&entryPoints);
    if (!ctx) {
        const char* home = getenv("HOME");
        LOGE("freerdp_client_context_new failed (HOME=%s, ctxSize=%zu, epSize=%u, epVer=%u)",
             home ? home : "(null)", sizeof(CasterClientContext),
             (unsigned)entryPoints.Size, (unsigned)entryPoints.Version);
        return 0;
    }
    LOGI("freerdp_client_context_new succeeded (HOME=%s)", getenv("HOME") ? getenv("HOME") : "(null)");
    CasterClientContext* cctx = (CasterClientContext*)ctx;
    if (callback) {
        jclass cls = (*env)->GetObjectClass(env, callback);
        cctx->callbackRef = (*env)->NewGlobalRef(env, callback);
        cctx->onFrameUpdatedMid = (*env)->GetMethodID(env, cls, "onFrameUpdated", "(IIII)V");
        cctx->onDesktopResizeMid = (*env)->GetMethodID(env, cls, "onDesktopResize", "(II)V");
        cctx->onVerifyCertMid = (*env)->GetMethodID(
            env, cls, "onVerifyCertificate",
            "(Ljava/lang/String;ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZLjava/lang/String;)I"
        );
        cctx->onClipboardTextMid = (*env)->GetMethodID(env, cls, "onClipboardText", "(Ljava/lang/String;)V");
        cctx->onDisconnectedMid = (*env)->GetMethodID(env, cls, "onDisconnected", "(ILjava/lang/String;)V");
        (*env)->DeleteLocalRef(env, cls);
    }
    return (jlong)(intptr_t)cctx;
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeSetSharedDrive(
    JNIEnv* env, jobject thiz, jlong handle, jstring jname, jstring jpath
) {
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->common.context.settings || !jname || !jpath) return;
    rdpSettings* settings = cctx->common.context.settings;
    const char* name = (*env)->GetStringUTFChars(env, jname, NULL);
    const char* path = (*env)->GetStringUTFChars(env, jpath, NULL);
    if (name && name[0] && path && path[0]) {
        const char* args[2] = { name, path };
        RDPDR_DEVICE* dev = freerdp_device_new(RDPDR_DTYP_FILESYSTEM, 2, args);
        if (dev) {
            freerdp_settings_set_bool(settings, FreeRDP_DeviceRedirection, TRUE);
            if (!freerdp_device_collection_add(settings, dev)) {
                freerdp_device_free(dev);
            }
        }
    }
    (*env)->ReleaseStringUTFChars(env, jname, name);
    (*env)->ReleaseStringUTFChars(env, jpath, path);
}

JNIEXPORT jboolean JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeConnect(
    JNIEnv* env, jobject thiz, jlong handle,
    jstring jhost, jint port, jstring juser, jstring jpass, jstring jdomain,
    jint width, jint height
) {
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->common.context.instance || !cctx->common.context.settings) return JNI_FALSE;

    const char* host = (*env)->GetStringUTFChars(env, jhost, NULL);
    const char* user = (*env)->GetStringUTFChars(env, juser, NULL);
    const char* pass = (*env)->GetStringUTFChars(env, jpass, NULL);
    const char* domain = (*env)->GetStringUTFChars(env, jdomain, NULL);

    rdpSettings* settings = cctx->common.context.settings;
    freerdp_settings_set_string(settings, FreeRDP_ServerHostname, host);
    freerdp_settings_set_uint32(settings, FreeRDP_ServerPort, (UINT32)port);
    if (user && user[0]) freerdp_settings_set_string(settings, FreeRDP_Username, user);
    if (pass && pass[0]) freerdp_settings_set_string(settings, FreeRDP_Password, pass);
    if (domain && domain[0]) freerdp_settings_set_string(settings, FreeRDP_Domain, domain);
    freerdp_settings_set_uint32(settings, FreeRDP_DesktopWidth, (UINT32)width);
    freerdp_settings_set_uint32(settings, FreeRDP_DesktopHeight, (UINT32)height);

    LOGI("RDP connecting to %s:%d userLen=%zu passLen=%zu %dx%d",
         host ? host : "", (int)port,
         user ? strlen(user) : 0, pass ? strlen(pass) : 0,
         (int)width, (int)height);

    (*env)->ReleaseStringUTFChars(env, jhost, host);
    (*env)->ReleaseStringUTFChars(env, juser, user);
    (*env)->ReleaseStringUTFChars(env, jpass, pass);
    (*env)->ReleaseStringUTFChars(env, jdomain, domain);

    cctx->stopRequested = FALSE;
    return freerdp_connect(cctx->common.context.instance) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeRunLoop(JNIEnv* env, jobject thiz, jlong handle) {
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->common.context.instance) return;
    rdpContext* context = &cctx->common.context;
    freerdp* instance = context->instance;
    HANDLE handles[64];

    while (!cctx->stopRequested && !freerdp_shall_disconnect_context(context)) {
        DWORD nCount = freerdp_get_event_handles(context, handles, 64);
        if (nCount == 0) break;
        DWORD status = WaitForMultipleObjects(nCount, handles, FALSE, 16);
        if (status == WAIT_FAILED) break;
        if (!freerdp_check_event_handles(context)) break;
    }

    UINT32 err = freerdp_get_last_error(context);
    const char* errStr = freerdp_get_last_error_string(err);
    if (cctx->callbackRef && cctx->onDisconnectedMid) {
        jstring jmsg = (*env)->NewStringUTF(env, errStr ? errStr : "");
        (*env)->CallVoidMethod(env, cctx->callbackRef, cctx->onDisconnectedMid, (jint)err, jmsg);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        (*env)->DeleteLocalRef(env, jmsg);
    }
}

JNIEXPORT jboolean JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeCopyBitmap(
    JNIEnv* env, jobject thiz, jlong handle, jobject bitmap, jboolean forceFull
) {
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !bitmap) return JNI_FALSE;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return JNI_FALSE;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return JNI_FALSE;

    void* dstPixels = NULL;
    if (AndroidBitmap_lockPixels(env, bitmap, &dstPixels) != ANDROID_BITMAP_RESULT_SUCCESS || !dstPixels) {
        return JNI_FALSE;
    }

    jboolean copied = JNI_FALSE;
    pthread_mutex_lock(&cctx->fbLock);
    rdpGdi* gdi = cctx->common.context.gdi;
    if (gdi && gdi->primary_buffer && (UINT32)gdi->width == info.width && (UINT32)gdi->height == info.height) {
        BOOL full = forceFull || cctx->fullCopyPending;
        INT32 l = full ? 0 : cctx->dirtyLeft;
        INT32 t = full ? 0 : cctx->dirtyTop;
        INT32 r = full ? gdi->width : cctx->dirtyRight;
        INT32 b = full ? gdi->height : cctx->dirtyBottom;
        if (l < 0) l = 0;
        if (t < 0) t = 0;
        if (r > gdi->width) r = gdi->width;
        if (b > gdi->height) b = gdi->height;
        if (r > l && b > t) {
            BYTE* srcBase = gdi->primary_buffer;
            BYTE* dstBase = (BYTE*)dstPixels;
            UINT32 srcStride = (UINT32)gdi->stride;
            UINT32 dstStride = info.stride;
            size_t copyBytes = (size_t)(r - l) * 4;
            for (INT32 y = t; y < b; y++) {
                memcpy(dstBase + (size_t)y * dstStride + (size_t)l * 4,
                       srcBase + (size_t)y * srcStride + (size_t)l * 4,
                       copyBytes);
            }
            cctx->fullCopyPending = FALSE;
            reset_dirty(cctx);
            copied = JNI_TRUE;
        }
    }
    pthread_mutex_unlock(&cctx->fbLock);
    AndroidBitmap_unlockPixels(env, bitmap);
    return copied;
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeRequestResize(
    JNIEnv* env, jobject thiz, jlong handle, jint width, jint height
) {
    (void)env;
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->disp || !cctx->disp->SendMonitorLayout) return;
    if (width < 200 || height < 200) return;

    DISPLAY_CONTROL_MONITOR_LAYOUT layout;
    memset(&layout, 0, sizeof(layout));
    layout.Flags = DISPLAY_CONTROL_MONITOR_PRIMARY;
    layout.Left = 0;
    layout.Top = 0;
    layout.Width = (UINT32)(width & ~1);
    layout.Height = (UINT32)(height & ~1);
    layout.PhysicalWidth = layout.Width;
    layout.PhysicalHeight = layout.Height;
    layout.Orientation = (width >= height) ? 0 : 90;
    layout.DesktopScaleFactor = 100;
    layout.DeviceScaleFactor = 100;
    cctx->disp->SendMonitorLayout(cctx->disp, 1, &layout);
}

JNIEXPORT jstring JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeGetLastErrorString(
    JNIEnv* env, jobject thiz, jlong handle
) {
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx) return (*env)->NewStringUTF(env, "Unknown RDP error");
    UINT32 err = freerdp_get_last_error(&cctx->common.context);
    const char* str = freerdp_get_last_error_string(err);
    return (*env)->NewStringUTF(env, str ? str : "RDP connection failed");
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeSendPointer(
    JNIEnv* env, jobject thiz, jlong handle, jint flags, jint x, jint y
) {
    (void)env;
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->common.context.input) return;
    pthread_mutex_lock(&cctx->inputLock);
    if (!cctx->stopRequested && cctx->connected && cctx->common.context.input) {
        freerdp_input_send_mouse_event(cctx->common.context.input, (UINT16)flags, (UINT16)x, (UINT16)y);
    }
    pthread_mutex_unlock(&cctx->inputLock);
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeSendKey(
    JNIEnv* env, jobject thiz, jlong handle, jint scancode, jboolean extended, jboolean release
) {
    (void)env;
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->common.context.input) return;
    UINT16 flags = release ? KBD_FLAGS_RELEASE : KBD_FLAGS_DOWN;
    if (extended) flags |= KBD_FLAGS_EXTENDED;
    pthread_mutex_lock(&cctx->inputLock);
    if (!cctx->stopRequested && cctx->connected && cctx->common.context.input) {
        freerdp_input_send_keyboard_event(cctx->common.context.input, flags, (UINT8)scancode);
    }
    pthread_mutex_unlock(&cctx->inputLock);
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeSendUnicode(
    JNIEnv* env, jobject thiz, jlong handle, jint codeUnit, jboolean release
) {
    (void)env;
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->common.context.input) return;
    UINT16 flags = release ? KBD_FLAGS_RELEASE : 0;
    pthread_mutex_lock(&cctx->inputLock);
    if (!cctx->stopRequested && cctx->connected && cctx->common.context.input) {
        freerdp_input_send_unicode_keyboard_event(cctx->common.context.input, flags, (UINT16)codeUnit);
    }
    pthread_mutex_unlock(&cctx->inputLock);
}

JNIEXPORT jboolean JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeSetClipboardText(
    JNIEnv* env, jobject thiz, jlong handle, jstring jtext
) {
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !jtext) return JNI_FALSE;

    jsize len = (*env)->GetStringLength(env, jtext);
    if (len <= 0) return JNI_FALSE;
    const jchar* chars = (*env)->GetStringChars(env, jtext, NULL);
    if (!chars) return JNI_FALSE;

    /* Count UTF-16 code units with LF -> CRLF normalization for Windows clipboard compatibility. */
    size_t outChars = 0;
    for (jsize i = 0; i < len; i++) {
        if (chars[i] == '\n' && (i == 0 || chars[i - 1] != '\r')) outChars++;
        outChars++;
    }
    if ((outChars + 1) * sizeof(jchar) > CASTER_MAX_CLIP_BYTES) {
        (*env)->ReleaseStringChars(env, jtext, chars);
        return JNI_FALSE;
    }

    size_t byteLen = (outChars + 1) * sizeof(jchar);
    jchar* buf = (jchar*)malloc(byteLen);
    if (!buf) {
        (*env)->ReleaseStringChars(env, jtext, chars);
        return JNI_FALSE;
    }
    size_t pos = 0;
    for (jsize i = 0; i < len; i++) {
        if (chars[i] == '\n' && (i == 0 || chars[i - 1] != '\r')) {
            buf[pos++] = '\r';
        }
        buf[pos++] = chars[i];
    }
    buf[pos] = 0;
    (*env)->ReleaseStringChars(env, jtext, chars);

    pthread_mutex_lock(&cctx->clipLock);
    free(cctx->localClipUtf16);
    cctx->localClipUtf16 = (BYTE*)buf;
    cctx->localClipLen = (UINT32)byteLen;
    CliprdrClientContext* clip = cctx->cliprdr;
    BOOL ready = cctx->clipReady;
    pthread_mutex_unlock(&cctx->clipLock);

    if (clip && ready) {
        return caster_cliprdr_send_format_list(clip) == CHANNEL_RC_OK ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeDisconnect(JNIEnv* env, jobject thiz, jlong handle) {
    (void)env;
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx || !cctx->common.context.instance) return;
    /* Thread-safe abort only: never call freerdp_disconnect() from another thread while
     * freerdp_connect() or nativeRunLoop() is executing. The owning worker thread calls
     * freerdp_disconnect() + freerdp_client_context_free() inside nativeDestroy(). */
    cctx->stopRequested = TRUE;
    freerdp_abort_connect_context(&cctx->common.context);
}

JNIEXPORT void JNICALL
Java_mano_algo_caster_remote_FreeRdpNative_nativeDestroy(JNIEnv* env, jobject thiz, jlong handle) {
    (void)thiz;
    CasterClientContext* cctx = (CasterClientContext*)(intptr_t)handle;
    if (!cctx) return;
    cctx->stopRequested = TRUE;
    pthread_mutex_lock(&cctx->inputLock);
    cctx->connected = FALSE;
    pthread_mutex_unlock(&cctx->inputLock);
    if (cctx->common.context.instance) {
        freerdp_disconnect(cctx->common.context.instance);
    }
    if (cctx->callbackRef) {
        (*env)->DeleteGlobalRef(env, cctx->callbackRef);
        cctx->callbackRef = NULL;
    }
    freerdp_client_context_free(&cctx->common.context);
}
