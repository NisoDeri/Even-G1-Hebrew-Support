import * as Clipboard from "expo-clipboard"
import CoreModule from "core"
import {useState} from "react"
import {View, ScrollView, Platform, TouchableOpacity, TextInput} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

const SPEED_PRESETS = [
  {label: "Slow", wpm: 80},
  {label: "Normal", wpm: 150},
  {label: "Fast", wpm: 300},
  {label: "Very Fast", wpm: 500},
]

const FONT_SIZES = ["Small", "Medium", "Large"] as const

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

export default function TeleprompterScreen() {
  const {goBack} = useNavigationHistory()

  const [scriptText, setScriptText] = useState("")
  const [scrollSpeed, setScrollSpeed] = useState(150)
  const [fontSize, setFontSize] = useState<(typeof FONT_SIZES)[number]>("Medium")
  const [autoScroll, setAutoScroll] = useState(true)
  const [isRunning, setIsRunning] = useState(false)

  const wordCount = scriptText.trim() ? scriptText.trim().split(/\s+/).length : 0

  const handleImportClipboard = async () => {
    try {
      const text = await Clipboard.getStringAsync()
      if (text && text.length > 0) {
        setScriptText(text)
        Toast.show({type: "success", text1: "Clipboard imported", text2: `${text.trim().split(/\s+/).length} words`})
      } else {
        Toast.show({type: "info", text1: "Clipboard is empty"})
      }
    } catch {
      Toast.show({type: "error", text1: "Failed to read clipboard"})
    }
  }

  const handleStart = async () => {
    if (!scriptText.trim()) {
      Toast.show({type: "error", text1: "No script text", text2: "Enter or paste text before starting"})
      return
    }
    try {
      await CoreModule.startTeleprompter(scriptText, autoScroll, scrollSpeed)
      setIsRunning(true)
      Toast.show({type: "success", text1: "Teleprompter started"})
    } catch {
      Toast.show({type: "error", text1: "Failed to start teleprompter"})
    }
  }

  const handleStop = async () => {
    try {
      await CoreModule.stopTeleprompter()
      setIsRunning(false)
      Toast.show({type: "info", text1: "Teleprompter stopped"})
    } catch {
      Toast.show({type: "error", text1: "Failed to stop teleprompter"})
    }
  }

  const handleNextPage = async () => {
    try {
      await CoreModule.teleprompterNextPage()
    } catch {
      Toast.show({type: "error", text1: "Failed to go to next page"})
    }
  }

  const handlePrevPage = async () => {
    try {
      await CoreModule.teleprompterPrevPage()
    } catch {
      Toast.show({type: "error", text1: "Failed to go to previous page"})
    }
  }

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Teleprompter" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: "#888", textAlign: "center"}}>
            This feature requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Teleprompter" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* Script Input */}
        <SectionHeader title="Script Text" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <TextInput
            value={scriptText}
            onChangeText={setScriptText}
            placeholder="Paste or type your script here..."
            placeholderTextColor="#555"
            multiline
            textAlignVertical="top"
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 14,
              fontSize: 15,
              color: "#E8E8E8",
              minHeight: 200,
              margin: 12,
            }}
          />
          <View style={{
            flexDirection: "row",
            justifyContent: "space-between",
            alignItems: "center",
            paddingHorizontal: 16,
            paddingBottom: 12,
          }}>
            <Text style={{color: "#888", fontSize: 12}}>
              {wordCount} {wordCount === 1 ? "word" : "words"}
            </Text>
            <TouchableOpacity
              onPress={handleImportClipboard}
              style={{
                backgroundColor: "#3A3A3C",
                borderRadius: 8,
                paddingVertical: 8,
                paddingHorizontal: 14,
              }}
            >
              <Text style={{color: "#007AFF", fontWeight: "600", fontSize: 13}}>Import from Clipboard</Text>
            </TouchableOpacity>
          </View>
        </View>

        {/* Speed Selection */}
        <SectionHeader title={`Scroll Speed (${scrollSpeed} WPM)`} />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{flexDirection: "row", padding: 8, gap: 6}}>
            {SPEED_PRESETS.map((preset) => {
              const selected = scrollSpeed === preset.wpm
              return (
                <TouchableOpacity
                  key={preset.wpm}
                  onPress={() => setScrollSpeed(preset.wpm)}
                  style={{
                    flex: 1,
                    backgroundColor: selected ? "#007AFF" : "#3A3A3C",
                    borderRadius: 8,
                    paddingVertical: 10,
                    alignItems: "center",
                  }}
                >
                  <Text style={{color: selected ? "#FFFFFF" : "#E8E8E8", fontWeight: "600", fontSize: 13}}>
                    {preset.label}
                  </Text>
                  <Text style={{color: selected ? "#FFFFFFCC" : "#888", fontSize: 11, marginTop: 2}}>
                    {preset.wpm}
                  </Text>
                </TouchableOpacity>
              )
            })}
          </View>
        </View>

        {/* Font Size */}
        <SectionHeader title="Font Size" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{flexDirection: "row", padding: 8, gap: 6}}>
            {FONT_SIZES.map((size) => {
              const selected = fontSize === size
              return (
                <TouchableOpacity
                  key={size}
                  onPress={() => setFontSize(size)}
                  style={{
                    flex: 1,
                    backgroundColor: selected ? "#007AFF" : "#3A3A3C",
                    borderRadius: 8,
                    paddingVertical: 12,
                    alignItems: "center",
                  }}
                >
                  <Text style={{color: selected ? "#FFFFFF" : "#E8E8E8", fontWeight: "600", fontSize: 14}}>
                    {size}
                  </Text>
                </TouchableOpacity>
              )
            })}
          </View>
        </View>

        {/* Auto-Scroll Toggle */}
        <SectionHeader title="Options" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{
            flexDirection: "row",
            justifyContent: "space-between",
            alignItems: "center",
            paddingVertical: 14,
            paddingHorizontal: 16,
          }}>
            <View>
              <Text style={{color: "#E8E8E8", fontSize: 15}}>Auto-Scroll</Text>
              <Text style={{color: "#666", fontSize: 11, marginTop: 2}}>Automatically advance text at set speed</Text>
            </View>
            <Switch value={autoScroll} onValueChange={setAutoScroll} />
          </View>
        </View>

        {/* Control Buttons */}
        <SectionHeader title="Controls" />
        {!isRunning ? (
          <TouchableOpacity
            onPress={handleStart}
            style={{
              backgroundColor: "#007AFF",
              borderRadius: 12,
              padding: 16,
              alignItems: "center",
            }}
          >
            <Text style={{color: "#FFFFFF", fontWeight: "700", fontSize: 17}}>Start Teleprompter</Text>
          </TouchableOpacity>
        ) : (
          <View style={{gap: 10}}>
            <TouchableOpacity
              onPress={handleStop}
              style={{
                backgroundColor: "#FF3B30",
                borderRadius: 12,
                padding: 16,
                alignItems: "center",
              }}
            >
              <Text style={{color: "#FFFFFF", fontWeight: "700", fontSize: 17}}>Stop</Text>
            </TouchableOpacity>

            <View style={{flexDirection: "row", gap: 10}}>
              <TouchableOpacity
                onPress={handlePrevPage}
                style={{
                  flex: 1,
                  backgroundColor: "#2C2C2E",
                  borderRadius: 12,
                  padding: 14,
                  alignItems: "center",
                }}
              >
                <Text style={{color: "#E8E8E8", fontWeight: "600", fontSize: 15}}>Previous Page</Text>
              </TouchableOpacity>
              <TouchableOpacity
                onPress={handleNextPage}
                style={{
                  flex: 1,
                  backgroundColor: "#2C2C2E",
                  borderRadius: 12,
                  padding: 14,
                  alignItems: "center",
                }}
              >
                <Text style={{color: "#E8E8E8", fontWeight: "600", fontSize: 15}}>Next Page</Text>
              </TouchableOpacity>
            </View>
          </View>
        )}

        {/* Instructions */}
        <View style={{padding: 8, marginTop: 12}}>
          <Text style={{fontSize: 12, color: "#666", lineHeight: 20}}>
            <Text style={{fontWeight: "600", color: "#888"}}>Tips:</Text>
            {"\n"}Paste your script above and press Start to display on glasses.
            {"\n"}Use Previous/Next Page to navigate manually.
            {"\n"}Auto-scroll advances text at your chosen speed.
            {"\n"}The glasses display is 576x136 pixels monochrome.
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
