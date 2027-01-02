// Rucksage – local AI engine based on llama.cpp
// Independent of JNI, so it can also be tested on a PC.
#pragma once

#include <atomic>
#include <string>
#include <vector>

struct llama_model;
struct llama_context;
struct mtmd_context;
struct common_sampler;
struct common_chat_templates;

namespace rk {

struct Msg {
    std::string role;     // "system", "user", "assistant"
    std::string content;
};

enum Result : int {
    OK           = 0,
    NOT_LOADED   = 1,
    DECODE_ERROR = 2,
    TOO_LONG     = 3,
    ABORTED      = 4,
    TEMPLATE_ERR = 5,
};

class Engine {
public:
    // Loads the CPU backends (from the native library directory) and initialises llama.cpp.
    static void backend_init(const char * lib_dir);

    // Load a model; returns 0 on success.
    int  load(const std::string & path, int n_ctx, int n_threads);
    void unload();
    bool loaded() const { return model_ != nullptr && ctx_ != nullptr; }

    // Formats the whole chat with the model's template, processes the prompt
    // (with a prefix cache where possible) and prepares the answer.
    int start_turn(const std::vector<Msg> & msgs, int max_new_tokens);

    // Load the image part (vision projector, "mmproj" file) of the loaded model.
    int  load_vision(const std::string & mmproj_path, int n_threads);
    bool has_vision() const { return mtmd_ != nullptr; }

    // Like start_turn, but with an image (JPEG/PNG bytes) in the message msgs[image_msg].
    int start_turn_image(const std::vector<Msg> & msgs, const std::string & image, int image_msg, int max_new_tokens);

    // Produces the next piece of text. Returns false when the answer is complete.
    bool next(std::string & out);

    // Set how random the answers are (call after load).
    void set_sampling(float temp, int top_k, float top_p, float min_p, float repeat_penalty, float dry = 0.8f);

    // Aborts running computations (thread-safe).
    void request_abort() { abort_.store(true); }

    int  prompt_tokens() const { return last_prompt_tokens_; }
    int  reused_tokens() const { return last_reused_tokens_; }
    int  n_ctx() const { return n_ctx_; }
    std::string info() const;

private:
    int decode_range(const std::vector<int> & toks, int from, bool logits_last);
    std::string format_chat(const std::vector<Msg> & msgs) const;
    void begin_generation(int max_new_tokens);
    void reset_cache();

    static bool abort_cb(void * data);

    llama_model *             model_     = nullptr;
    llama_context *           ctx_       = nullptr;
    common_sampler *          sampler_   = nullptr;
    common_chat_templates *   templates_ = nullptr;

    mtmd_context *            mtmd_      = nullptr;

    std::vector<int> cache_;          // Tokens currently in the KV memory (position = index)
    bool cache_valid_ = true;         // after an image cache_ no longer matches the memory
    int  n_past_      = 0;            // used positions in the KV memory
    std::string      pending_utf8_;   // incomplete UTF-8 characters
    int  n_ctx_            = 0;
    int  n_batch_          = 512;
    int  max_new_          = 0;
    int  generated_        = 0;
    bool done_             = true;
    int  last_prompt_tokens_ = 0;
    int  last_reused_tokens_ = 0;
    std::atomic<bool> abort_{false};
};

} // namespace rk
