#!/usr/bin/env bb
(ns core
  (:require [babashka.cli     :as cli]
            [babashka.fs      :as fs]
            [vtt.core         :refer [cues->vtt]]
            [vtt.parser       :refer [parse-vtt]]
            [whisper.core     :refer [parse-json-str]]
            [transcript.shift :refer [shift-cues]]))

;; ---------------------------------------------------------------------------
;; I/O actions — all side effects live here and nowhere else
;; ---------------------------------------------------------------------------

(defn- die!
  "Prints `msg` to stderr and exits 1."
  [msg]
  (binding [*out* *err*]
    (println (str "error: " msg)))
  (System/exit 1))

(defn- read-input!
  "Reads from `path`, or stdin when path is nil or \"-\"."
  [path]
  (cond
    (or (nil? path) (= "-" path)) (slurp *in*)
    (fs/exists? path)             (slurp path)
    :else                         (die! (str "file not found: " path))))

(defn- write-output!
  "Writes `content` to `path`, or stdout when path is nil.
   Prints confirmation to stderr when writing to a file."
  [path content]
  (if path
    (do (spit path content)
        (binding [*out* *err*]
          (println (str "written: " path))))
    (print content)))

(defn- derive-output-path
  "Derives a default output path from an input path and a suffix.
   e.g. (derive-output-path \"foo/bar.json\" \".vtt\") → \"foo/bar.vtt\""
  [input-path new-ext]
  (when input-path
    (str (fs/strip-ext input-path) new-ext)))

;; ---------------------------------------------------------------------------
;; Commands — thin orchestration over pure namespaces
;; ---------------------------------------------------------------------------

(defn cmd-convert
  "Convert Whisper or Auphonic JSON → VTT."
  [{:keys [input output]}]
  (let [content (read-input! input)
        result  (parse-json-str content)]
    (if-let [err (:error result)]
      (die! err)
      (let [out (or output (derive-output-path input ".vtt"))]
        (write-output! out (cues->vtt (:cues result)))))))

(defn cmd-shift
  "Shift all cue timestamps in a VTT file by a fixed number of seconds."
  [{:keys [input output by]}]
  (when-not by
    (die! "--by <seconds> is required"))
  (let [offset  (try (parse-double (str by))
                     (catch Exception _ (die! (str "--by must be a number, got: " by))))
        content (read-input! input)
        result  (parse-vtt content)]
    (if-let [err (:error result)]
      (die! err)
      (let [out    (or output (derive-output-path input ".shifted.vtt"))
            shifted (shift-cues offset (:cues result))]
        (write-output! out (cues->vtt shifted))))))

;; ---------------------------------------------------------------------------
;; CLI specs
;; ---------------------------------------------------------------------------

(def ^:private common-spec
  {:input  {:alias :i
            :desc  "Input file path (omit or use - for stdin)"}
   :output {:alias :o
            :desc  "Output file path (omit to auto-derive; use - for stdout)"}
   :help   {:coerce :boolean :alias :h :desc "Show this help"}})

(def ^:private shift-spec
  (merge common-spec
         {:by {:alias :b
               :desc  "Seconds to add to every cue timestamp (required)"}}))

(defn- help [cmd desc spec]
  (println (str "Usage: bb " cmd " [OPTIONS]\n\n" desc "\n"))
  (println (cli/format-opts {:spec spec}))
  (println)
  (println "Output defaults:")
  (println "  convert  input.json → input.vtt  (or stdout if no --input)")
  (println "  shift    input.vtt  → input.shifted.vtt (or stdout if no --input)"))

;; ---------------------------------------------------------------------------
;; Dispatch
;; ---------------------------------------------------------------------------

(defn dispatch [args]
  (case (first args)
    "convert"
    (let [opts (cli/parse-opts (rest args) {:spec common-spec})]
      (if (:help opts)
        (help "convert" "Convert Whisper or Auphonic JSON to WebVTT." common-spec)
        (cmd-convert opts)))

    "shift"
    (let [opts (cli/parse-opts (rest args) {:spec shift-spec})]
      (if (:help opts)
        (help "shift" "Shift all cue timestamps by a fixed number of seconds." shift-spec)
        (cmd-shift opts)))

    ;; Default: show usage
    (do
      (println "vtt-tools — WebVTT utilities\n")
      (println "Commands:")
      (println "  convert   Convert Whisper or Auphonic JSON → WebVTT")
      (println "  shift     Shift all cue timestamps by a fixed offset")
      (println)
      (println "Options:")
      (println "  bb <command> --help   Show command-specific help")
      (println)
      (println "Examples:")
      (println "  bb convert -i transcript.json")
      (println "  bb convert -i transcript.json -o transcript.vtt")
      (println "  bb shift -i transcript.vtt --by 30")
      (println "  bb shift -i transcript.vtt --by 30 -o shifted.vtt")
      (println "  bb convert -i transcript.json | bb shift --by 30")
      (println "  cat transcript.json | bb convert | bb shift --by 30"))))

(when (= *file* (System/getProperty "babashka.file"))
  (dispatch *command-line-args*))
