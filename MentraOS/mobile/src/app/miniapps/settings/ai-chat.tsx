import CoreModule from "core"
import {useState, useEffect, useRef, useCallback} from "react"
import {
  View,
  ScrollView,
  TextInput,
  TouchableOpacity,
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {SETTINGS, useSetting} from "@/stores/settings"

interface ChatMessage {
  role: string
  content: string
}

function MessageBubble({msg, onSendToGlasses, onCopy}: {
  msg: ChatMessage
  onSendToGlasses: () => void
  onCopy: () => void
}) {
  const isUser = msg.role === "user"
  return (
    <View style={{
      alignSelf: isUser ? "flex-end" : "flex-start",
      maxWidth: "85%",
      marginBottom: 10,
    }}>
      <View style={{
        backgroundColor: isUser ? "#3A3820" : "#2C2C2E",
        borderRadius: 16,
        borderBottomRightRadius: isUser ? 4 : 16,
        borderBottomLeftRadius: isUser ? 16 : 4,
        paddingHorizontal: 14,
        paddingVertical: 10,
      }}>
        <Text style={{
          color: isUser ? "#FEF991" : "#E8E8E8",
          fontSize: 14,
          lineHeight: 20,
        }}>
          {msg.content}
        </Text>
      </View>
      {!isUser && (
        <View style={{flexDirection: "row", gap: 12, marginTop: 4, marginLeft: 4}}>
          <TouchableOpacity onPress={onSendToGlasses}>
            <Text style={{color: "#666", fontSize: 11}}>Send to Glasses</Text>
          </TouchableOpacity>
          <TouchableOpacity onPress={onCopy}>
            <Text style={{color: "#666", fontSize: 11}}>Copy</Text>
          </TouchableOpacity>
        </View>
      )}
    </View>
  )
}

export default function AIChatScreen() {
  const {goBack, push} = useNavigationHistory()
  const [provider] = useSetting(SETTINGS.ai_provider.key)

  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [inputText, setInputText] = useState("")
  const [isThinking, setIsThinking] = useState(false)
  const [isActive, setIsActive] = useState(false)
  const scrollRef = useRef<ScrollView>(null)
  const pollRef = useRef<ReturnType<typeof setInterval> | null>(null)

  useEffect(() => {
    initChat()
    return () => {
      if (pollRef.current) clearInterval(pollRef.current)
    }
  }, [])

  const initChat = async () => {
    try {
      const active = await CoreModule.isAIActive()
      setIsActive(active)
      if (!active) {
        await CoreModule.activateAI()
        setIsActive(true)
      }
      const history = await CoreModule.getAIConversationHistory()
      if (history && history.length > 0) {
        setMessages(history)
      }
    } catch {}
  }

  const refreshHistory = useCallback(async () => {
    try {
      const history = await CoreModule.getAIConversationHistory()
      if (history && history.length > messages.length) {
        setMessages(history)
        setIsThinking(false)
      }
    } catch {}
  }, [messages.length])

  const sendMessage = async () => {
    const text = inputText.trim()
    if (!text || isThinking) return

    const userMsg: ChatMessage = {role: "user", content: text}
    setMessages((prev) => [...prev, userMsg])
    setInputText("")
    setIsThinking(true)

    // Scroll to bottom
    setTimeout(() => scrollRef.current?.scrollToEnd({animated: true}), 100)

    try {
      await CoreModule.sendAITextQuery(text)
      // Poll for response since the native side processes asynchronously
      let attempts = 0
      pollRef.current = setInterval(async () => {
        attempts++
        try {
          const history = await CoreModule.getAIConversationHistory()
          if (history && history.length > messages.length + 1) {
            setMessages(history)
            setIsThinking(false)
            if (pollRef.current) {
              clearInterval(pollRef.current)
              pollRef.current = null
            }
          }
        } catch {}
        if (attempts > 30) {
          // Give up after 30 seconds
          setIsThinking(false)
          if (pollRef.current) {
            clearInterval(pollRef.current)
            pollRef.current = null
          }
        }
      }, 1000)
    } catch {
      setIsThinking(false)
      Toast.show({type: "error", text1: "Failed to send message"})
    }
  }

  const sendToGlasses = async (content: string) => {
    try {
      await CoreModule.sendAITextQuery(content)
      Toast.show({type: "success", text1: "Sent to glasses"})
    } catch {
      Toast.show({type: "error", text1: "Failed to send"})
    }
  }

  const copyToClipboard = async (content: string) => {
    try {
      const Clipboard = await import("expo-clipboard")
      await Clipboard.setStringAsync(content)
      Toast.show({type: "success", text1: "Copied"})
    } catch {
      Toast.show({type: "error", text1: "Copy failed"})
    }
  }

  const clearChat = async () => {
    try {
      await CoreModule.clearAIHistory()
      setMessages([])
      Toast.show({type: "info", text1: "Chat cleared"})
    } catch {}
  }

  const providerLabel = provider === "groq" ? "Groq Llama 3.3" : "Gemini 2.5 Flash"

  return (
    <Screen preset="fixed" className="px-0">
      <Header
        title="AI Assistant"
        leftIcon="chevron-left"
        onLeftPress={goBack}
        rightIcon="settings"
        onRightPress={() => push("/miniapps/settings/ai-config")}
      />

      <KeyboardAvoidingView
        style={{flex: 1}}
        behavior={Platform.OS === "ios" ? "padding" : undefined}
        keyboardVerticalOffset={90}>
        {/* Provider bar */}
        <View style={{
          flexDirection: "row",
          justifyContent: "space-between",
          alignItems: "center",
          paddingHorizontal: 16,
          paddingVertical: 8,
          borderBottomWidth: 0.5,
          borderBottomColor: "#333",
        }}>
          <Text style={{color: "#666", fontSize: 12}}>
            {providerLabel}
          </Text>
          {messages.length > 0 && (
            <TouchableOpacity onPress={clearChat}>
              <Text style={{color: "#FF6B6B", fontSize: 12}}>Clear Chat</Text>
            </TouchableOpacity>
          )}
        </View>

        {/* Messages */}
        <ScrollView
          ref={scrollRef}
          style={{flex: 1}}
          contentContainerStyle={{padding: 16, paddingBottom: 8}}
          onContentSizeChange={() => scrollRef.current?.scrollToEnd({animated: true})}>
          {messages.length === 0 && !isThinking && (
            <View style={{flex: 1, alignItems: "center", paddingTop: 60}}>
              <Icon name="world-download" size={48} color="#333" />
              <Text style={{color: "#555", fontSize: 16, fontWeight: "600", marginTop: 16}}>
                AI Assistant
              </Text>
              <Text style={{color: "#444", fontSize: 13, textAlign: "center", marginTop: 8, lineHeight: 20, maxWidth: 280}}>
                Ask anything. Responses are displayed on your glasses.{"\n\n"}
                On glasses: long-press left TouchBar to use voice.
              </Text>
            </View>
          )}

          {messages.map((msg, i) => (
            <MessageBubble
              key={i}
              msg={msg}
              onSendToGlasses={() => sendToGlasses(msg.content)}
              onCopy={() => copyToClipboard(msg.content)}
            />
          ))}

          {isThinking && (
            <View style={{
              alignSelf: "flex-start",
              backgroundColor: "#2C2C2E",
              borderRadius: 16,
              borderBottomLeftRadius: 4,
              paddingHorizontal: 16,
              paddingVertical: 12,
              marginBottom: 10,
            }}>
              <View style={{flexDirection: "row", gap: 4}}>
                <View style={{width: 6, height: 6, borderRadius: 3, backgroundColor: "#666"}} />
                <View style={{width: 6, height: 6, borderRadius: 3, backgroundColor: "#555"}} />
                <View style={{width: 6, height: 6, borderRadius: 3, backgroundColor: "#444"}} />
              </View>
            </View>
          )}
        </ScrollView>

        {/* Input bar */}
        <View style={{
          flexDirection: "row",
          alignItems: "flex-end",
          paddingHorizontal: 12,
          paddingVertical: 10,
          borderTopWidth: 0.5,
          borderTopColor: "#333",
          backgroundColor: "#1C1C1E",
          gap: 8,
        }}>
          <TextInput
            value={inputText}
            onChangeText={setInputText}
            placeholder="Type a message..."
            placeholderTextColor="#555"
            multiline
            maxLength={2000}
            style={{
              flex: 1,
              backgroundColor: "#2C2C2E",
              borderRadius: 20,
              paddingHorizontal: 16,
              paddingVertical: 10,
              paddingTop: 10,
              fontSize: 14,
              color: "#E8E8E8",
              maxHeight: 100,
            }}
            onSubmitEditing={sendMessage}
            blurOnSubmit={false}
          />
          <TouchableOpacity
            onPress={sendMessage}
            disabled={!inputText.trim() || isThinking}
            style={{
              width: 40,
              height: 40,
              borderRadius: 20,
              backgroundColor: inputText.trim() && !isThinking ? "#FEF991" : "#333",
              alignItems: "center",
              justifyContent: "center",
            }}>
            {isThinking ? (
              <ActivityIndicator size="small" color="#888" />
            ) : (
              <Icon name="send" size={18} color={inputText.trim() ? "#1C1C1E" : "#666"} />
            )}
          </TouchableOpacity>
        </View>
      </KeyboardAvoidingView>
    </Screen>
  )
}
