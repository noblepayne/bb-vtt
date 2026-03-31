(ns whisper.core
  (:require [cheshire.core  :as json]
            [clojure.string :as str]))

;; ---------------------------------------------------------------------------
;; Data shapes
;;
;; Whisper JSON (Groq / OpenAI) — top-level object:
;;   {:task "transcribe" :language "en" :duration 1403.8
;;    :text "full text..."
;;    :segments [{:id 0 :start 0.0 :end 3.36 :text "..." ...}]
;;    :x_groq {...}}         ← optional extra keys are fine
;;
;; Auphonic JSON — bare array of segments:
;;   [{:start 0.018 :end 3.138 :text "..." :confidence 1.0
;;     :timestamps [...] :newpara true}]
;;
;; Internal cue shape (both normalise to this):
;;   {:start float :end float :text string :speaker (optional string)}
;; ---------------------------------------------------------------------------

;; ---------------------------------------------------------------------------
;; Validation predicates — pure
;; ---------------------------------------------------------------------------

(defn- valid-segment? [seg]
  (and (map? seg)
       (number? (:start seg))
       (number? (:end seg))
       (string? (:text seg))))

(defn valid-whisper?
  "Returns true if `m` looks like a Whisper/Groq transcription response."
  [m]
  (and (map? m)
       (string? (:task m))
       (string? (:language m))
       (number? (:duration m))
       (string? (:text m))
       (sequential? (:segments m))
       (every? valid-segment? (:segments m))))

(defn valid-auphonic?
  "Returns true if `v` looks like an Auphonic transcript array."
  [v]
  (and (sequential? v)
       (seq v)
       (every? valid-segment? v)))

;; ---------------------------------------------------------------------------
;; Format detection — pure
;; ---------------------------------------------------------------------------

(defn detect-format
  "Returns :whisper, :auphonic, or :unknown."
  [data]
  (cond
    (valid-whisper? data)  :whisper
    (valid-auphonic? data) :auphonic
    :else                  :unknown))

;; ---------------------------------------------------------------------------
;; Normalisation — pure calculations
;; Both formats produce {:start float :end float :text string}
;; ---------------------------------------------------------------------------

(defn- ->cue
  "Converts a segment to internal cue format.
   Includes :speaker if present (Auphonic diarization)."
  [seg]
  (cond-> {:start (:start seg)
           :end   (:end seg)
           :text  (str/trim (:text seg))}
    (:speaker seg) (assoc :speaker (:speaker seg))))

(defn whisper->cues  [data] (mapv ->cue (:segments data)))
(defn auphonic->cues [data] (mapv ->cue data))

;; ---------------------------------------------------------------------------
;; Top-level entry point
;; Returns {:cues [...] :format :whisper|:auphonic}
;;      or {:error "..."}
;; ---------------------------------------------------------------------------

(defn parse-json-str
  "Parses a JSON string and extracts cues regardless of Whisper or Auphonic format.
   Returns {:cues [...] :format kw} or {:error string}."
  [json-str]
  (try
    (let [data   (json/parse-string json-str true)
          format (detect-format data)]
      (case format
        :whisper  {:cues (whisper->cues data)  :format :whisper}
        :auphonic {:cues (auphonic->cues data) :format :auphonic}
        :unknown  {:error (str "Unrecognised JSON shape. "
                               "Expected Whisper object with :segments "
                               "or Auphonic bare array.")}))
    (catch Exception e
      {:error (str "Failed to parse JSON: " (.getMessage e))})))
