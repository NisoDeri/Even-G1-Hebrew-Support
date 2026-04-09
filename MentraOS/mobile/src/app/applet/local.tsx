import {useLocalSearchParams} from "expo-router"
import {useRef, useState, useEffect} from "react"
import {View, StyleSheet} from "react-native"
import Animated, {useSharedValue, useAnimatedStyle, withTiming} from "react-native-reanimated"
import {Screen, Text} from "@/components/ignite"
import LoadingOverlay from "@/components/ui/LoadingOverlay"
import {useAppletStatusStore} from "@/stores/applets"
import {Image} from "expo-image"
import composer from "@/services/Composer"
import LocalMiniApp from "@/components/home/LocalMiniApp"
import {scheduleOnRN} from "react-native-worklets"
import {MiniAppDualButtonHeader} from "@/components/miniapps/DualButton"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

export default function LocalMiniAppPage() {
  const {appName, packageName, version} = useLocalSearchParams()
  const viewShotRef = useRef<View>(null)
  const [html, setHtml] = useState<string | null>(null)
  const [showLoadingOverlay, setShowLoadingOverlay] = useState(true)
  const {push} = useNavigationHistory()

  const contentOpacity = useSharedValue(0)
  const loadingOpacity = useSharedValue(1)

  const contentAnimatedStyle = useAnimatedStyle(() => ({
    opacity: contentOpacity.value,
  }))

  const loadingAnimatedStyle = useAnimatedStyle(() => ({
    opacity: loadingOpacity.value,
  }))

  if (typeof packageName !== "string") {
    return (
      <Screen preset="fixed" safeAreaEdges={["top"]}>
        <View style={{flex: 1, justifyContent: "center", alignItems: "center"}}>
          <Text>Missing required parameters</Text>
        </View>
      </Screen>
    )
  }

  useEffect(() => {
    const loadHtml = async () => {
      const htmlRes = composer.getLocalMiniAppHtml(packageName, (version as string) ?? "1.0.0")
      if (htmlRes.is_ok()) {
        setHtml(htmlRes.value)
      } else {
        console.error("LOCAL: Error getting local mini app html", htmlRes.error)
        setHtml(`<html><body style="background:#111;color:#aaa;font-family:sans-serif;display:flex;justify-content:center;align-items:center;height:100vh;margin:0"><div style="text-align:center"><h2>${appName || packageName}</h2><p>This feature requires a local mini app bundle.<br/>It may not be installed yet.</p></div></body></html>`)
      }

      contentOpacity.value = withTiming(1, {duration: 200})
      loadingOpacity.value = withTiming(0, {duration: 600}, (finished) => {
        if (finished) {
          scheduleOnRN(() => setShowLoadingOverlay(false))
        }
      })
    }
    loadHtml()
  }, [packageName, version])

  const getScreenshot = () => {
    const screenshot = useAppletStatusStore.getState().apps.find((a) => a.packageName === packageName)?.screenshot
    if (screenshot) {
      return <Image source={{uri: screenshot}} style={StyleSheet.absoluteFill} />
    }
    return null
  }

  return (
    <Screen preset="fixed" safeAreaEdges={["top"]} KeyboardAvoidingViewProps={{enabled: true}} ref={viewShotRef}>
      <MiniAppDualButtonHeader
        packageName={packageName}
        viewShotRef={viewShotRef}
        onEllipsisPress={() => {
          push("/applet/settings", {
            packageName: packageName as string,
            appName: (appName as string) ?? packageName,
            fromWebView: "true",
          })
        }}
      />
      <View style={{flex: 1, marginHorizontal: -24}}>
        {showLoadingOverlay && (
          <Animated.View style={[StyleSheet.absoluteFill, loadingAnimatedStyle, {zIndex: 1}]} pointerEvents="none">
            {getScreenshot() || <LoadingOverlay />}
          </Animated.View>
        )}
        <Animated.View style={[{flex: 1}, contentAnimatedStyle]}>
          {html && <LocalMiniApp html={html} packageName={packageName} />}
        </Animated.View>
      </View>
    </Screen>
  )
}
