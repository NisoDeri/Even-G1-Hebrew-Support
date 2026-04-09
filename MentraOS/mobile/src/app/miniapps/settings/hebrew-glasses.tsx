import CoreModule from "core"
import {useState, useEffect, useCallback} from "react"
import {View, ScrollView, TextInput, Pressable, FlatList, ActivityIndicator, Image, Platform, TouchableOpacity} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"

interface InstalledApp {
  packageName: string
  appName: string
  isBlocked: boolean
  icon: string | null
}

interface QueueEntry {
  id: string
  appName: string
  title: string
  body: string
  timestamp: number
  hasHebrew: boolean
  pageCount: number
}

export default function HebrewGlassesScreen() {
  const {theme} = useAppTheme()
  const {goBack} = useNavigationHistory()

  const [isActive, setIsActive] = useState(false)
  const [mirrorApps, setMirrorApps] = useSetting(SETTINGS.hebrew_mirror_apps.key)
  const [hebrewImageEnabled, setHebrewImageEnabled] = useSetting(SETTINGS.hebrew_mirroring_enabled.key)
  const [imageForLatin, setImageForLatin] = useSetting(SETTINGS.hebrew_image_for_latin.key)
  const [dismissTimeout, setDismissTimeout] = useSetting("notification_dismiss_seconds")
  const [dndMode, setDndMode] = useSetting("notification_dnd")
  const [queue, setQueue] = useState<QueueEntry[]>([])
  const [testText, setTestText] = useState("שלום עולם! זהו טקסט ניסיון בעברית 🇮🇱")
  const [apps, setApps] = useState<InstalledApp[]>([])
  const [loadingApps, setLoadingApps] = useState(false)
  const [showAppPicker, setShowAppPicker] = useState(false)

  useEffect(() => {
    checkActiveState()
    refreshQueue()
  }, [])

  const checkActiveState = async () => {
    try {
      const active = await CoreModule.isHebrewNotificationsActive()
      setIsActive(active)
    } catch {}
  }

  const toggleFeature = async (value: boolean) => {
    try {
      if (value) {
        await CoreModule.activateHebrewNotifications()
      } else {
        await CoreModule.deactivateHebrewNotifications()
      }
      setIsActive(value)
      setHebrewImageEnabled(value)
      Toast.show({
        type: value ? "success" : "info",
        text1: value ? "Hebrew mirroring activated" : "Hebrew mirroring deactivated",
      })
    } catch (error) {
      Toast.show({type: "error", text1: "Failed to toggle feature"})
    }
  }

  const refreshQueue = async () => {
    try {
      const q = await CoreModule.getHebrewNotificationQueue()
      setQueue(q)
    } catch {}
  }

  const sendTestText = async () => {
    try {
      await CoreModule.sendHebrewText(testText)
      Toast.show({type: "success", text1: "Sent to glasses"})
    } catch (error) {
      Toast.show({type: "error", text1: "Failed to send"})
    }
  }

  const clearQueue = async () => {
    try {
      await CoreModule.clearHebrewNotificationQueue()
      setQueue([])
      Toast.show({type: "info", text1: "Queue cleared"})
    } catch {}
  }

  const loadApps = async () => {
    setLoadingApps(true)
    try {
      const installedApps = await CoreModule.getInstalledApps()
      setApps(installedApps.sort((a: InstalledApp, b: InstalledApp) => a.appName.localeCompare(b.appName)))
    } catch {}
    setLoadingApps(false)
  }

  const toggleMirrorApp = useCallback(
    (packageName: string) => {
      const current: string[] = Array.isArray(mirrorApps) ? mirrorApps : []
      if (current.includes(packageName)) {
        setMirrorApps(current.filter((p: string) => p !== packageName))
      } else {
        setMirrorApps([...current, packageName])
      }
    },
    [mirrorApps],
  )

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Hebrew on Glasses" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: theme.colors.textDim, textAlign: "center"}}>
            This feature requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  return (
    <Screen preset="scroll">
      <Header title="Hebrew on Glasses" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{padding: 16, gap: 16}}>
        {/* Main Toggle */}
        <View
          style={{
            backgroundColor: theme.colors.card,
            borderRadius: 12,
            padding: 16,
            borderWidth: 1,
            borderColor: theme.colors.border,
          }}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center"}}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={{fontSize: 16, fontWeight: "600", color: theme.colors.text}}>Mirror Hebrew Notifications</Text>
              <Text style={{fontSize: 13, color: theme.colors.textDim, marginTop: 4}}>
                Render Hebrew text as images on your G1 glasses
              </Text>
            </View>
            <Switch value={isActive} onValueChange={toggleFeature} />
          </View>
        </View>

        {/* Settings */}
        <View
          style={{
            backgroundColor: theme.colors.card,
            borderRadius: 12,
            borderWidth: 1,
            borderColor: theme.colors.border,
            overflow: "hidden",
          }}>
          <View
            style={{
              flexDirection: "row",
              justifyContent: "space-between",
              alignItems: "center",
              padding: 16,
              borderBottomWidth: 1,
              borderBottomColor: theme.colors.border,
            }}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={{fontSize: 14, fontWeight: "500", color: theme.colors.text}}>
                Image mode for Latin text too
              </Text>
              <Text style={{fontSize: 12, color: theme.colors.textDim, marginTop: 2}}>
                Also render non-Hebrew notifications as images
              </Text>
            </View>
            <Switch value={!!imageForLatin} onValueChange={(v) => setImageForLatin(v)} />
          </View>

          <View
            style={{
              flexDirection: "row",
              justifyContent: "space-between",
              alignItems: "center",
              padding: 16,
              borderBottomWidth: 1,
              borderBottomColor: theme.colors.border,
            }}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={{fontSize: 14, fontWeight: "500", color: theme.colors.text}}>
                Do Not Disturb
              </Text>
              <Text style={{fontSize: 12, color: theme.colors.textDim, marginTop: 2}}>
                Block all notification display on glasses
              </Text>
            </View>
            <Switch value={!!dndMode} onValueChange={(v) => setDndMode(v)} />
          </View>

          <View style={{
            padding: 16,
            borderBottomWidth: 1,
            borderBottomColor: theme.colors.border,
          }}>
            <Text style={{fontSize: 14, fontWeight: "500", color: theme.colors.text, marginBottom: 8}}>
              Auto-dismiss timeout
            </Text>
            <View style={{flexDirection: "row", gap: 6}}>
              {[5, 10, 15, 30].map((sec) => {
                const current = (typeof dismissTimeout === "number" ? dismissTimeout : 10)
                const isSelected = current === sec
                return (
                  <TouchableOpacity
                    key={sec}
                    onPress={() => setDismissTimeout(sec)}
                    style={{
                      flex: 1,
                      backgroundColor: isSelected ? "#3A3820" : "#1C1C1E",
                      borderRadius: 8,
                      paddingVertical: 8,
                      alignItems: "center",
                    }}>
                    <Text style={{
                      color: isSelected ? "#FEF991" : "#888",
                      fontSize: 12, fontWeight: "600",
                    }}>{sec}s</Text>
                  </TouchableOpacity>
                )
              })}
            </View>
          </View>

          <Pressable
            onPress={() => {
              setShowAppPicker(!showAppPicker)
              if (!showAppPicker && apps.length === 0) loadApps()
            }}
            style={{padding: 16}}>
            <Text style={{fontSize: 14, fontWeight: "500", color: theme.colors.text}}>
              Select apps to mirror
            </Text>
            <Text style={{fontSize: 12, color: theme.colors.textDim, marginTop: 2}}>
              {Array.isArray(mirrorApps) && mirrorApps.length > 0
                ? `${mirrorApps.length} app(s) selected`
                : "All apps (tap to filter)"}
            </Text>
          </Pressable>
        </View>

        {/* App Picker */}
        {showAppPicker && (
          <View
            style={{
              backgroundColor: theme.colors.card,
              borderRadius: 12,
              borderWidth: 1,
              borderColor: theme.colors.border,
              maxHeight: 300,
            }}>
            {loadingApps ? (
              <View style={{padding: 24, alignItems: "center"}}>
                <ActivityIndicator color={theme.colors.foreground} />
              </View>
            ) : (
              <FlatList
                data={apps}
                keyExtractor={(item) => item.packageName}
                style={{maxHeight: 280}}
                renderItem={({item}) => {
                  const isSelected = Array.isArray(mirrorApps) && mirrorApps.includes(item.packageName)
                  return (
                    <Pressable
                      onPress={() => toggleMirrorApp(item.packageName)}
                      style={{
                        flexDirection: "row",
                        alignItems: "center",
                        padding: 12,
                        borderBottomWidth: 1,
                        borderBottomColor: theme.colors.border,
                      }}>
                      {item.icon ? (
                        <Image
                          source={{uri: item.icon}}
                          style={{width: 28, height: 28, borderRadius: 6, marginRight: 10}}
                        />
                      ) : (
                        <View
                          style={{
                            width: 28,
                            height: 28,
                            borderRadius: 6,
                            marginRight: 10,
                            backgroundColor: theme.colors.primary_foreground,
                            justifyContent: "center",
                            alignItems: "center",
                          }}>
                          <Text style={{fontSize: 12, fontWeight: "600"}}>{item.appName[0]}</Text>
                        </View>
                      )}
                      <Text style={{flex: 1, fontSize: 13, color: theme.colors.text}}>{item.appName}</Text>
                      <View
                        style={{
                          width: 20,
                          height: 20,
                          borderRadius: 4,
                          borderWidth: 2,
                          borderColor: isSelected ? theme.colors.primary : theme.colors.muted_foreground,
                          backgroundColor: isSelected ? theme.colors.primary : "transparent",
                          justifyContent: "center",
                          alignItems: "center",
                        }}>
                        {isSelected && <Text style={{color: "#fff", fontSize: 12, fontWeight: "bold"}}>✓</Text>}
                      </View>
                    </Pressable>
                  )
                }}
              />
            )}
          </View>
        )}

        {/* Test / Debug */}
        <View
          style={{
            backgroundColor: theme.colors.card,
            borderRadius: 12,
            padding: 16,
            borderWidth: 1,
            borderColor: theme.colors.border,
          }}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>
            Test Hebrew Display
          </Text>
          <TextInput
            value={testText}
            onChangeText={setTestText}
            multiline
            style={{
              borderWidth: 1,
              borderColor: theme.colors.border,
              borderRadius: 8,
              padding: 10,
              fontSize: 14,
              color: theme.colors.text,
              minHeight: 60,
              textAlign: "right",
              writingDirection: "rtl",
            }}
          />
          <View style={{flexDirection: "row", gap: 8, marginTop: 10}}>
            <Pressable
              onPress={sendTestText}
              style={{
                flex: 1,
                backgroundColor: theme.colors.primary,
                borderRadius: 8,
                padding: 10,
                alignItems: "center",
              }}>
              <Text style={{color: theme.colors.primary_foreground, fontWeight: "600", fontSize: 14}}>
                Send to Glasses
              </Text>
            </Pressable>
          </View>
        </View>

        {/* Queue Debug */}
        <View
          style={{
            backgroundColor: theme.colors.card,
            borderRadius: 12,
            padding: 16,
            borderWidth: 1,
            borderColor: theme.colors.border,
          }}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginBottom: 8}}>
            <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text}}>
              Notification Queue ({queue.length})
            </Text>
            <View style={{flexDirection: "row", gap: 8}}>
              <Pressable
                onPress={refreshQueue}
                style={{
                  backgroundColor: theme.colors.primary_foreground,
                  borderRadius: 6,
                  paddingHorizontal: 10,
                  paddingVertical: 4,
                }}>
                <Text style={{fontSize: 12, color: theme.colors.text}}>Refresh</Text>
              </Pressable>
              <Pressable
                onPress={clearQueue}
                style={{
                  backgroundColor: theme.colors.primary_foreground,
                  borderRadius: 6,
                  paddingHorizontal: 10,
                  paddingVertical: 4,
                }}>
                <Text style={{fontSize: 12, color: theme.colors.text}}>Clear</Text>
              </Pressable>
            </View>
          </View>

          {queue.length === 0 ? (
            <Text style={{fontSize: 12, color: theme.colors.textDim, fontStyle: "italic"}}>
              No notifications in queue. Activate mirroring and receive a notification to see it here.
            </Text>
          ) : (
            queue.slice(0, 10).map((entry, i) => (
              <View
                key={entry.id}
                style={{
                  paddingVertical: 8,
                  borderTopWidth: i > 0 ? 1 : 0,
                  borderTopColor: theme.colors.border,
                }}>
                <View style={{flexDirection: "row", justifyContent: "space-between"}}>
                  <Text style={{fontSize: 12, fontWeight: "600", color: theme.colors.text}}>
                    {entry.appName}: {entry.title}
                  </Text>
                  {entry.hasHebrew && (
                    <Text style={{fontSize: 10, color: theme.colors.primary, fontWeight: "600"}}>HE</Text>
                  )}
                </View>
                <Text style={{fontSize: 11, color: theme.colors.textDim}} numberOfLines={1}>
                  {entry.body}
                </Text>
              </View>
            ))
          )}
        </View>

        {/* Instructions */}
        <View style={{padding: 4}}>
          <Text style={{fontSize: 12, color: theme.colors.textDim, lineHeight: 18}}>
            <Text style={{fontWeight: "600"}}>On the glasses:</Text>
            {"\n"}• Right tap = next notification/page
            {"\n"}• Left tap = previous notification/page
            {"\n"}• Double tap = exit notification view
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
