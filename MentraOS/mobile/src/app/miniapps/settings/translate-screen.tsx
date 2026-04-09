import CoreModule from "core"
import {useState} from "react"
import {View, ScrollView, Platform, TouchableOpacity, TextInput, ActivityIndicator} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

const LANGUAGES = [
  {code: "auto", label: "Auto"},
  {code: "en", label: "English"},
  {code: "he", label: "Hebrew"},
  {code: "ar", label: "Arabic"},
  {code: "ru", label: "Russian"},
  {code: "fr", label: "French"},
  {code: "es", label: "Spanish"},
] as const

type LangCode = (typeof LANGUAGES)[number]["code"]

const TARGET_LANGUAGES = LANGUAGES.filter((l) => l.code !== "auto")

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

function LanguagePicker({
  languages,
  selected,
  onSelect,
}: {
  languages: readonly {code: string; label: string}[]
  selected: string
  onSelect: (code: string) => void
}) {
  return (
    <View style={{flexDirection: "row", flexWrap: "wrap", gap: 8}}>
      {languages.map((lang) => {
        const isSelected = lang.code === selected
        return (
          <TouchableOpacity
            key={lang.code}
            onPress={() => onSelect(lang.code)}
            style={{
              backgroundColor: isSelected ? "#007AFF" : "#2C2C2E",
              borderRadius: 8,
              paddingVertical: 8,
              paddingHorizontal: 14,
            }}
          >
            <Text style={{color: isSelected ? "#FFFFFF" : "#E8E8E8", fontSize: 14, fontWeight: isSelected ? "600" : "400"}}>
              {lang.label}
            </Text>
          </TouchableOpacity>
        )
      })}
    </View>
  )
}

async function translateText(text: string, sourceLang: string, targetLang: string): Promise<string> {
  const src = sourceLang === "auto" ? "en" : sourceLang
  const url = `https://api.mymemory.translated.net/get?q=${encodeURIComponent(text)}&langpair=${src}|${targetLang}`

  const controller = new AbortController()
  const timeout = setTimeout(() => controller.abort(), 10000)

  try {
    const response = await fetch(url, {signal: controller.signal})
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`)
    }
    const data = await response.json()
    if (data.responseStatus !== 200) {
      throw new Error(data.responseDetails || "Translation failed")
    }
    return data.responseData.translatedText
  } finally {
    clearTimeout(timeout)
  }
}

export default function TranslateScreen() {
  const {goBack} = useNavigationHistory()

  const [sourceLang, setSourceLang] = useState<LangCode>("auto")
  const [targetLang, setTargetLang] = useState<LangCode>("he")
  const [sourceText, setSourceText] = useState("")
  const [translatedText, setTranslatedText] = useState("")
  const [isLoading, setIsLoading] = useState(false)

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Translate" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: "#888", textAlign: "center"}}>
            This feature requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  const swapLanguages = () => {
    if (sourceLang === "auto") {
      Toast.show({type: "info", text1: "Cannot swap when source is Auto"})
      return
    }
    const prevSource = sourceLang
    const prevTarget = targetLang
    setSourceLang(prevTarget)
    setTargetLang(prevSource)
    if (translatedText) {
      setSourceText(translatedText)
      setTranslatedText(sourceText)
    }
  }

  const handleTranslate = async () => {
    if (!sourceText.trim()) return

    setIsLoading(true)
    try {
      const result = await translateText(sourceText.trim(), sourceLang, targetLang)
      setTranslatedText(result)
    } catch (error: any) {
      if (error?.name === "AbortError") {
        Toast.show({type: "error", text1: "Translation timed out", text2: "Please try again"})
      } else {
        Toast.show({type: "error", text1: "Translation failed", text2: error?.message || "Unknown error"})
      }
    } finally {
      setIsLoading(false)
    }
  }

  const handleSendToGlasses = async () => {
    if (!translatedText) {
      Toast.show({type: "info", text1: "Nothing to send", text2: "Translate some text first"})
      return
    }
    try {
      await CoreModule.displayTranslation(sourceText, translatedText, sourceLang, targetLang)
      Toast.show({type: "success", text1: "Sent to glasses"})
    } catch {
      Toast.show({type: "error", text1: "Failed to send to glasses"})
    }
  }

  const handleClear = () => {
    setSourceText("")
    setTranslatedText("")
  }

  const isEmpty = sourceText.trim().length === 0

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Translate" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* Source Language */}
        <SectionHeader title="Source Language" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <LanguagePicker languages={LANGUAGES} selected={sourceLang} onSelect={(c) => setSourceLang(c as LangCode)} />
        </View>

        {/* Swap Button */}
        <View style={{alignItems: "center", marginVertical: 12}}>
          <TouchableOpacity
            onPress={swapLanguages}
            style={{
              backgroundColor: "#2C2C2E",
              borderRadius: 20,
              width: 40,
              height: 40,
              justifyContent: "center",
              alignItems: "center",
            }}
          >
            <Icon name="arrow-down-up" size={20} color="#007AFF" />
          </TouchableOpacity>
        </View>

        {/* Target Language */}
        <SectionHeader title="Target Language" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <LanguagePicker
            languages={TARGET_LANGUAGES}
            selected={targetLang}
            onSelect={(c) => setTargetLang(c as LangCode)}
          />
        </View>

        {/* Source Text Input */}
        <SectionHeader title="Text to Translate" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <TextInput
            value={sourceText}
            onChangeText={setSourceText}
            placeholder="Enter text to translate..."
            placeholderTextColor="#555"
            multiline
            numberOfLines={4}
            textAlignVertical="top"
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 12,
              fontSize: 15,
              color: "#E8E8E8",
              minHeight: 100,
            }}
          />
          <Text style={{color: "#888", fontSize: 11, marginTop: 6, textAlign: "right"}}>
            {sourceText.length} characters
          </Text>
        </View>

        {/* Translate Button */}
        <TouchableOpacity
          onPress={handleTranslate}
          disabled={isEmpty || isLoading}
          style={{
            backgroundColor: isEmpty || isLoading ? "#1A3A5C" : "#007AFF",
            borderRadius: 12,
            padding: 16,
            alignItems: "center",
            marginTop: 16,
            flexDirection: "row",
            justifyContent: "center",
            gap: 8,
          }}
        >
          {isLoading && <ActivityIndicator size="small" color="#FFFFFF" />}
          <Text style={{color: isEmpty || isLoading ? "#6699CC" : "#FFFFFF", fontWeight: "600", fontSize: 16}}>
            {isLoading ? "Translating..." : "Translate"}
          </Text>
        </TouchableOpacity>

        {/* Result Display */}
        {translatedText.length > 0 && (
          <>
            <SectionHeader title="Translation" />
            <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
              <Text
                selectable
                style={{
                  color: "#E8E8E8",
                  fontSize: 18,
                  lineHeight: 26,
                }}
              >
                {translatedText}
              </Text>
            </View>

            {/* Send to Glasses */}
            <TouchableOpacity
              onPress={handleSendToGlasses}
              style={{
                backgroundColor: "#007AFF",
                borderRadius: 12,
                padding: 14,
                alignItems: "center",
                marginTop: 12,
                flexDirection: "row",
                justifyContent: "center",
                gap: 8,
              }}
            >
              <Icon name="glasses" size={18} color="#FFFFFF" />
              <Text style={{color: "#FFFFFF", fontWeight: "600", fontSize: 15}}>Send to Glasses</Text>
            </TouchableOpacity>
          </>
        )}

        {/* Clear Button */}
        {(sourceText.length > 0 || translatedText.length > 0) && (
          <TouchableOpacity
            onPress={handleClear}
            style={{
              backgroundColor: "#2C2C2E",
              borderRadius: 12,
              padding: 14,
              alignItems: "center",
              marginTop: 12,
            }}
          >
            <Text style={{color: "#E8E8E8", fontWeight: "500", fontSize: 15}}>Clear</Text>
          </TouchableOpacity>
        )}
      </ScrollView>
    </Screen>
  )
}
