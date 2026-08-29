#include <algorithm>
#include <android/log.h>
#include <cmath>
#include <iomanip>
#include <jni.h>
#include <sstream>
#include <string>
#include <unistd.h>
#include <vector>

#include "chat.h"
#include "common.h"
#include "ggml-backend.h"
#include "llama.h"
#include "logging.h"
#include "sampling.h"

template <class T>
static std::string join(const std::vector<T> &values,
                        const std::string &delim) {
  std::ostringstream str;
  for (size_t i = 0; i < values.size(); i++) {
    str << values[i];
    if (i < values.size() - 1) {
      str << delim;
    }
  }
  return str.str();
}

/**
 * LLama resources: context, model, batch and sampler
 */
constexpr int N_THREADS_MIN = 2;
constexpr int N_THREADS_MAX = 4;
constexpr int N_THREADS_HEADROOM = 2;

constexpr int DEFAULT_CONTEXT_SIZE = 4096;
constexpr int OVERFLOW_HEADROOM = 4;
constexpr int BATCH_SIZE = 256;
constexpr float DEFAULT_SAMPLER_TEMP = 0.6f;

static llama_model *g_model = nullptr;
static llama_context *g_context = nullptr;
static llama_batch g_batch;
static common_chat_templates_ptr g_chat_templates;
static common_sampler *g_sampler = nullptr;
static int g_n_past = 0;

extern "C" JNIEXPORT void JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_init(JNIEnv *env,
                                                     jobject /*unused*/,
                                                     jstring nativeLibDir) {
  llama_log_set(aichat_android_log_callback, nullptr);

  llama_backend_init();
  LOGi("Backend initiated; Static CPU backend loaded; Log handler set.");
}

extern "C" JNIEXPORT jint JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_load(JNIEnv *env, jobject,
                                                     jstring jmodel_path) {
  llama_model_params model_params = llama_model_default_params();

  const auto *model_path = env->GetStringUTFChars(jmodel_path, 0);
  LOGi("%s: Loading model from: %s", __func__, model_path);

  auto *model = llama_model_load_from_file(model_path, model_params);
  env->ReleaseStringUTFChars(jmodel_path, model_path);
  if (!model) {
    LOGe("%s: Failed to load model from file!", __func__);
    return 1;
  }
  g_model = model;
  LOGi("%s: Model loaded successfully!", __func__);
  return 0;
}

static llama_context *init_context(llama_model *model,
                                   const int n_ctx = DEFAULT_CONTEXT_SIZE) {
  if (!model) {
    LOGe("%s: model cannot be null", __func__);
    return nullptr;
  }

  const int n_threads =
      std::max(N_THREADS_MIN,
               std::min(N_THREADS_MAX, (int)sysconf(_SC_NPROCESSORS_ONLN) -
                                           N_THREADS_HEADROOM));
  LOGi("%s: Using %d threads", __func__, n_threads);

  llama_context_params ctx_params = llama_context_default_params();
  const int trained_context_size = llama_model_n_ctx_train(model);
  int final_ctx = n_ctx;
  if (trained_context_size > 0 && final_ctx > trained_context_size) {
    LOGw("%s: Enforcing trained context size %d...", __func__,
         trained_context_size);
    final_ctx = trained_context_size;
  }
  ctx_params.n_ctx = final_ctx;
  ctx_params.n_batch = BATCH_SIZE;
  ctx_params.n_ubatch = BATCH_SIZE;
  ctx_params.n_threads = n_threads;
  ctx_params.n_threads_batch = n_threads;
  auto *context = llama_init_from_model(g_model, ctx_params);
  if (context == nullptr) {
    LOGe("%s: llama_init_from_model() returned null", __func__);
  }
  return context;
}

static common_sampler *new_sampler(float temp) {
  if (!g_model)
    return nullptr;
  common_params_sampling sparams;
  sparams.temp = temp;
  sparams.top_p = 0.9f;
  return common_sampler_init(g_model, sparams);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_prepare(JNIEnv * /*env*/,
                                                        jobject /*unused*/) {
  if (!g_model) {
    LOGe("%s: Model is null when prepare is called", __func__);
    return 1;
  }

  if (g_context != nullptr) {
    LOGw("%s: Context was already initialized, freeing old context...",
         __func__);
    llama_free(g_context);
    g_context = nullptr;
  }

  g_context = init_context(g_model);
  if (!g_context) {
    LOGe("%s: Failed to create context!", __func__);
    return 2;
  }

  g_batch = llama_batch_init(BATCH_SIZE, 0, 1);
  g_chat_templates = common_chat_templates_init(g_model, "");
  if (!g_chat_templates) {
    LOGw("%s: Model has no built-in chat template, defaulting to generic "
         "template",
         __func__);
  }

  g_sampler = new_sampler(DEFAULT_SAMPLER_TEMP);
  if (!g_sampler) {
    LOGe("%s: Failed to initialize sampler!", __func__);
    return 3;
  }

  g_n_past = 0;
  LOGi("%s: Model and context prepared successfully!", __func__);
  return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_systemInfo(JNIEnv *env,
                                                           jobject) {
  return env->NewStringUTF(llama_print_system_info());
}

extern "C" JNIEXPORT jint JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_processSystemPrompt(
    JNIEnv *env, jobject, jstring jsystem_prompt) {
  if (!g_model || !g_context) {
    LOGe("%s: Model or context not initialized", __func__);
    return 1;
  }

  const auto *system_prompt = env->GetStringUTFChars(jsystem_prompt, 0);
  LOGi("%s: Setting system prompt: %s", __func__, system_prompt);

  if (g_chat_templates) {
    common_chat_msg msg;
    msg.role = "system";
    msg.content = system_prompt;
    std::vector<common_chat_msg> msgs = {msg};
    common_chat_templates_inputs inputs;
    inputs.messages = msgs;
    inputs.add_generation_prompt = false;
    common_chat_templates_apply(g_chat_templates.get(), inputs);
  }

  env->ReleaseStringUTFChars(jsystem_prompt, system_prompt);
  return 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_processUserPrompt(
    JNIEnv *env, jobject, jstring juser_prompt, jint n_predict) {
  if (!g_model || !g_context) {
    LOGe("%s: Model or context not initialized", __func__);
    return 1;
  }

  const auto *user_prompt = env->GetStringUTFChars(juser_prompt, 0);
  LOGi("%s: Processing user prompt: %s", __func__, user_prompt);

  std::string prompt_str;
  if (g_chat_templates) {
    common_chat_msg msg;
    msg.role = "user";
    msg.content = user_prompt;
    std::vector<common_chat_msg> msgs = {msg};
    common_chat_templates_inputs inputs;
    inputs.messages = msgs;
    inputs.add_generation_prompt = true;
    auto chat_params =
        common_chat_templates_apply(g_chat_templates.get(), inputs);
    prompt_str = chat_params.prompt;
  } else {
    prompt_str = "<|start_header_id|>user<|end_header_id|>\n\n" +
                 std::string(user_prompt) +
                 "<|eot_id|><|start_header_id|>assistant<|end_header_id|>\n\n";
  }
  env->ReleaseStringUTFChars(juser_prompt, user_prompt);

  const auto prompt_tokens =
      common_tokenize(g_context, prompt_str, g_n_past == 0, true);

  LOGi("%s: Tokenized prompt into %zu tokens", __func__, prompt_tokens.size());

  // Shift context if it exceeds the max context size
  const int n_ctx = llama_n_ctx(g_context);
  if (g_n_past + (int)prompt_tokens.size() >= n_ctx) {
    LOGw("%s: Context limit reached (g_n_past=%d, tokens=%zu, n_ctx=%d). "
         "Shifting context...",
         __func__, g_n_past, prompt_tokens.size(), n_ctx);
    const int n_keep = 128; // Keep system prompt tokens
    const int keep_actual = std::min(g_n_past, n_keep);

    // We free up space for prompt_tokens plus some headroom for the response
    int n_discard = g_n_past + prompt_tokens.size() - n_ctx + 256;
    if (n_discard > g_n_past - keep_actual) {
      n_discard = g_n_past - keep_actual;
    }

    if (n_discard > 0) {
      llama_memory_t mem = llama_get_memory(g_context);
      llama_memory_seq_rm(mem, 0, keep_actual, keep_actual + n_discard);
      llama_memory_seq_add(mem, 0, keep_actual + n_discard, g_n_past,
                           -n_discard);
      g_n_past -= n_discard;
      LOGi("%s: Context shifted. Discarded %d tokens. New g_n_past: %d",
           __func__, n_discard, g_n_past);
    } else {
      llama_memory_t mem = llama_get_memory(g_context);
      llama_memory_clear(mem, false);
      g_n_past = 0;
      LOGw("%s: Prompt too large, completely cleared context memory", __func__);
    }
  }

  // Ingest prompt tokens in chunks of BATCH_SIZE to prevent buffer overflow
  for (size_t i = 0; i < prompt_tokens.size(); i += BATCH_SIZE) {
    const size_t n_eval = std::min((size_t)BATCH_SIZE, prompt_tokens.size() - i);
    common_batch_clear(g_batch);

    for (size_t j = 0; j < n_eval; j++) {
      const bool is_last = (i + j == prompt_tokens.size() - 1);
      common_batch_add(g_batch, prompt_tokens[i + j], g_n_past + i + j, {0}, is_last);
    }

    if (llama_decode(g_context, g_batch) != 0) {
      LOGe("%s: llama_decode failed on prompt batch (offset %zu, size %zu)!", __func__, i, n_eval);
      return 2;
    }
  }

  g_n_past += prompt_tokens.size();
  LOGi("%s: Prompt (%zu tokens) ingested successfully in batches, ready for token generation",
       __func__, prompt_tokens.size());
  return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_generateNextToken(JNIEnv *env,
                                                                  jobject) {
  if (!g_model || !g_context || !g_sampler) {
    return nullptr;
  }

  const struct llama_vocab *vocab = llama_model_get_vocab(g_model);

  // Sample next token
  const llama_token new_token_id =
      common_sampler_sample(g_sampler, g_context, -1);
  common_sampler_accept(g_sampler, new_token_id, true);

  // Check if end of generation
  if (llama_vocab_is_eog(vocab, new_token_id)) {
    LOGi("%s: Reached end of generation (EOG token)", __func__);
    return nullptr;
  }

  // Convert token to piece text
  char buf[128];
  int n = llama_token_to_piece(vocab, new_token_id, buf, sizeof(buf), 0, true);
  if (n < 0) {
    LOGe("%s: Failed to convert token to piece", __func__);
    return nullptr;
  }
  std::string piece(buf, n);

  // Shift context if we are running out of space during generation
  const int n_ctx = llama_n_ctx(g_context);
  if (g_n_past >= n_ctx - 1) {
    LOGw("%s: Context limit reached during generation. Shifting context...",
         __func__);
    const int n_keep = 128;
    const int keep_actual = std::min(g_n_past, n_keep);
    int n_discard = (n_ctx - keep_actual) / 2;
    if (n_discard > 0) {
      llama_memory_t mem = llama_get_memory(g_context);
      llama_memory_seq_rm(mem, 0, keep_actual, keep_actual + n_discard);
      llama_memory_seq_add(mem, 0, keep_actual + n_discard, g_n_past,
                           -n_discard);
      g_n_past -= n_discard;
    } else {
      llama_memory_t mem = llama_get_memory(g_context);
      llama_memory_clear(mem, false);
      g_n_past = 0;
    }
  }

  // Feed generated token back into context for next step
  common_batch_clear(g_batch);
  common_batch_add(g_batch, new_token_id, g_n_past, {0}, true);

  if (llama_decode(g_context, g_batch) != 0) {
    LOGe("%s: llama_decode failed for next token step", __func__);
    return nullptr;
  }

  g_n_past += 1;

  return env->NewStringUTF(piece.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_unload(JNIEnv * /*env*/,
                                                       jobject /*unused*/) {
  LOGi("%s: Unloading model and freeing resources", __func__);
  if (g_sampler) {
    common_sampler_free(g_sampler);
    g_sampler = nullptr;
  }
  if (g_batch.token) {
    llama_batch_free(g_batch);
  }
  if (g_context) {
    llama_free(g_context);
    g_context = nullptr;
  }
  if (g_model) {
    llama_model_free(g_model);
    g_model = nullptr;
  }
  g_n_past = 0;
}

extern "C" JNIEXPORT void JNICALL
Java_com_my_aiassist_engine_InferenceEngineImpl_shutdown(JNIEnv * /*env*/,
                                                         jobject /*unused*/) {
  LOGi("%s: Shutting down backend", __func__);
  llama_backend_free();
}
