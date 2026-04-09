import CoreModule from "core"
import {useState, useEffect, useCallback, useMemo} from "react"
import {View, Platform, TextInput, FlatList, ActivityIndicator, Image} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"
import {$styles} from "@/theme"

interface InstalledApp {
  packageName: string
  appName: string
  isBlocked: boolean
  icon: string | null
}

// Fixed item height for consistent scrolling
const ITEM_HEIGHT = 64

export default function NotificationSettingsScreen() {
  const {theme, themed} = useAppTheme()
  const {goBack} = useNavigationHistory()

  const [apps, setApps] = useState<InstalledApp[]>([])
  const [blocklist, setBlocklist] = useSetting(SETTINGS.notifications_blocklist.key)
  const [searchQuery, setSearchQuery] = useState("")
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)

  useEffect(() => {
    loadInstalledApps()
  }, [])

  const loadInstalledApps = async () => {
    try {
      // console.log("Loading installed apps...")
      const installedApps = await CoreModule.getInstalledApps()
      // console.log(installedApps)

      // Sort alphabetically by app name
      let sortedApps = installedApps.sort((a: InstalledApp, b: InstalledApp) => a.appName.localeCompare(b.appName))

      // Set any apps in the blocklist to be disabled
      const currentBlocklist = Array.isArray(blocklist) ? blocklist : []
      sortedApps = sortedApps.map((app: InstalledApp) => ({
        ...app,
        isBlocked: currentBlocklist.includes(app.packageName),
      }))

      setApps(sortedApps)
    } catch (error) {
      console.error("Error loading apps:", error)
      Toast.show({
        type: "error",
        text1: "Failed to load apps",
        text2: "Please try again",
      })
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }

  useEffect(() => {
    loadInstalledApps()
  }, [blocklist])

  const toggleApp = useCallback(
    async (packageName: string, currentlyBlocked: boolean) => {
      try {
        const newBlockedState = !currentlyBlocked
        const currentBlocklist = Array.isArray(blocklist) ? blocklist : []

        // if the app is in the blacklist, remove it
        if (!newBlockedState) {
          // Remove from blocklist (filter out all instances to handle duplicates)
          setBlocklist(currentBlocklist.filter((appName: string) => appName !== packageName))
        } else {
          // Add to blocklist, using Set to remove any duplicates
          setBlocklist([...new Set([...currentBlocklist, packageName])])
        }

        // Update local state
        // setApps(prev => prev.map(app => (app.packageName === packageName ? {...app, isBlocked: newBlockedState} : app)))

        Toast.show({
          type: newBlockedState ? "info" : "success",
          text1: newBlockedState ? "Notifications blocked" : "Notifications enabled",
          text2: apps.find((a) => a.packageName === packageName)?.appName || packageName,
        })
      } catch (error) {
        console.error("Error toggling app:", error)
        Toast.show({
          type: "error",
          text1: "Failed to update setting",
        })
      }
    },
    [apps],
  )

  const onRefresh = useCallback(() => {
    setRefreshing(true)
    loadInstalledApps()
  }, [])

  // Define renderAppItem here, before any conditional returns
  const renderAppItem = useCallback(
    ({item}: {item: InstalledApp}) => (
      <View
        style={{
          flexDirection: "row",
          alignItems: "center",
          height: ITEM_HEIGHT,
          paddingHorizontal: 16,
          backgroundColor: "#2C2C2E",
          borderBottomWidth: 0.5,
          borderBottomColor: "#333",
        }}>
        <View
          style={{
            width: 36,
            height: 36,
            marginRight: 12,
            borderRadius: 8,
            backgroundColor: "#1C1C1E",
            alignItems: "center",
            justifyContent: "center",
            overflow: "hidden",
          }}>
          {item.icon ? (
            <Image
              source={{uri: `data:image/png;base64,${item.icon}`}}
              style={{width: 32, height: 32, borderRadius: 6}}
              resizeMode="contain"
            />
          ) : (
            <Text style={{fontSize: 16, color: "#888", fontWeight: "600"}}>
              {item.appName.charAt(0).toUpperCase()}
            </Text>
          )}
        </View>

        <View style={{flex: 1, marginRight: 12, justifyContent: "center"}}>
          <Text
            style={{
              fontSize: 14,
              fontWeight: "500",
              color: "#E8E8E8",
            }}
            numberOfLines={1}>
            {item.appName}
          </Text>
        </View>

        <Switch value={!item.isBlocked} onValueChange={() => toggleApp(item.packageName, item.isBlocked)} />
      </View>
    ),
    [theme, toggleApp],
  )

  // Simplified getItemLayout with consistent height
  const getItemLayout = useCallback(
    (_: any, index: number) => ({
      length: ITEM_HEIGHT,
      offset: ITEM_HEIGHT * index,
      index,
    }),
    [],
  )

  // Memoize filtered apps to prevent recalculation
  const filteredApps = useMemo(
    () =>
      apps.filter(
        (app) =>
          app.appName.toLowerCase().includes(searchQuery.toLowerCase()) ||
          app.packageName.toLowerCase().includes(searchQuery.toLowerCase()),
      ),
    [apps, searchQuery],
  )

  // Extract keyExtractor to prevent recreation
  const keyExtractor = useCallback((item: InstalledApp) => item.packageName, [])

  if (loading) {
    return (
      <Screen preset="fixed">
        <Header title="Notification Settings" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center"}}>
          <ActivityIndicator size="large" color={theme.colors.foreground} />
          <Text style={{color: theme.colors.textDim, marginTop: theme.spacing.s4}}>Loading apps...</Text>
        </View>
      </Screen>
    )
  }

  // Show iOS message if on iOS
  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Notification Settings" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: theme.spacing.s6}}>
          <Text
            style={{
              fontSize: 18,
              fontWeight: "600",
              color: theme.colors.text,
              textAlign: "center",
              marginBottom: theme.spacing.s4,
            }}>
            iOS Notification Settings
          </Text>
          <Text style={{color: theme.colors.textDim, textAlign: "center", lineHeight: 22}}>
            Notification settings are not implemented yet in iOS.
          </Text>
        </View>
      </Screen>
    )
  }

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Notifications" leftIcon="chevron-left" onLeftPress={goBack} />

      <View style={{paddingHorizontal: 16, paddingVertical: 10}}>
        <Text style={{fontSize: 13, color: "#888", lineHeight: 18, marginBottom: 8}}>
          Control which apps can send notifications to your glasses. Hebrew content is automatically rendered as bitmaps.
        </Text>
      </View>

      <View style={{paddingHorizontal: 16, paddingBottom: 10}}>
        <TextInput
          placeholder="Search apps..."
          placeholderTextColor="#555"
          value={searchQuery}
          onChangeText={setSearchQuery}
          style={{
            backgroundColor: "#2C2C2E",
            borderRadius: 10,
            paddingHorizontal: 14,
            paddingVertical: 10,
            fontSize: 15,
            color: "#E8E8E8",
          }}
        />
      </View>

      <View style={{paddingHorizontal: 16, paddingVertical: 8, borderBottomWidth: 0.5, borderBottomColor: "#333"}}>
        <Text style={{fontSize: 12, color: "#888", fontWeight: "500"}}>
          {filteredApps.filter((app) => !app.isBlocked).length} of {filteredApps.length} apps enabled
        </Text>
      </View>

      {/* Apps List - Simplified settings */}
      <FlatList
        data={filteredApps}
        keyExtractor={keyExtractor}
        renderItem={renderAppItem}
        contentContainerStyle={{paddingBottom: theme.spacing.s8}}
        onRefresh={onRefresh}
        refreshing={refreshing}
        getItemLayout={getItemLayout}
        removeClippedSubviews={false}
        maxToRenderPerBatch={20}
        windowSize={21}
        initialNumToRender={20}
        updateCellsBatchingPeriod={50}
        maintainVisibleContentPosition={{minIndexForVisible: 0}}
        ListEmptyComponent={
          <View style={{flex: 1, alignItems: "center", marginTop: theme.spacing.s12}}>
            <Text style={{color: theme.colors.textDim}}>
              {searchQuery ? "No apps found matching your search" : "No apps found"}
            </Text>
          </View>
        }
      />
    </Screen>
  )
}
