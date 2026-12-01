import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Image,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { getProductById } from '../api/productApi';
import { CameraButton } from '../components/CameraButton';
import { ProductCard } from '../components/ProductCard';
import { ApiError, Product } from '../types';

type State =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'success'; product: Product };

interface Props {
  productId?: number;
}

const toMessage = (error: unknown) =>
  error instanceof ApiError ? error.message : 'Something went wrong.';

export function ProductScreen({ productId = 1 }: Props) {
  const insets = useSafeAreaInsets();
  const [state, setState] = useState<State>({ status: 'loading' });
  const [refreshing, setRefreshing] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const [photoUri, setPhotoUri] = useState<string | null>(null);
  const [photoFailed, setPhotoFailed] = useState(false);

  const onPhotoCaptured = useCallback((uri: string) => {
    setPhotoFailed(false);
    setPhotoUri(uri);
  }, []);

  useEffect(() => {
    const controller = new AbortController();

    getProductById(productId, { signal: controller.signal })
      .then(product => setState({ status: 'success', product }))
      .catch(error => {
        if (error instanceof ApiError && error.kind === 'cancelled') {
          return; // unmounted or superseded – ignore
        }
        setState({ status: 'error', message: toMessage(error) });
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setRefreshing(false);
        }
      });

    return () => controller.abort();
  }, [productId, reloadKey]);

  const retry = useCallback(() => {
    setState({ status: 'loading' });
    setReloadKey(k => k + 1);
  }, []);

  const refresh = useCallback(() => {
    setRefreshing(true);
    setReloadKey(k => k + 1);
  }, []);

  if (state.status === 'loading') {
    return (
      <View style={[styles.center, { paddingTop: insets.top }]}>
        <ActivityIndicator size="large" />
        <Text style={styles.muted}>Loading product…</Text>
      </View>
    );
  }

  if (state.status === 'error') {
    return (
      <View style={[styles.center, { paddingTop: insets.top }]}>
        <Text style={styles.errorTitle}>Couldn't load product</Text>
        <Text style={styles.muted}>{state.message}</Text>
        <Pressable
          accessibilityRole="button"
          onPress={retry}
          style={styles.retry}
        >
          <Text style={styles.retryLabel}>Retry</Text>
        </Pressable>
      </View>
    );
  }

  return (
    <ScrollView
      style={styles.screen}
      contentContainerStyle={[
        styles.content,
        { paddingTop: insets.top + 16, paddingBottom: insets.bottom + 24 },
      ]}
      refreshControl={
        <RefreshControl refreshing={refreshing} onRefresh={refresh} />
      }
    >
      <ProductCard product={state.product} />

      <View style={styles.section}>
        <Text style={styles.sectionTitle}>Product photo</Text>
        <CameraButton
          onPhotoCaptured={onPhotoCaptured}
          label={photoUri ? 'Retake Photo' : 'Capture Photo'}
        />
        {photoUri &&
          (photoFailed ? (
            <Text style={styles.muted}>
              The captured photo could not be displayed.
            </Text>
          ) : (
            <Image
              testID="captured-photo"
              source={{ uri: photoUri }}
              style={styles.photo}
              resizeMode="cover"
              accessibilityLabel="Captured photo"
              onError={() => setPhotoFailed(true)}
            />
          ))}
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: '#f6f7f9' },
  content: { paddingHorizontal: 16, gap: 16 },
  section: { gap: 12 },
  sectionTitle: { fontSize: 16, fontWeight: '600', color: '#111' },
  photo: { width: '100%', aspectRatio: 3 / 4, borderRadius: 12 },
  center: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: 24,
    gap: 12,
    backgroundColor: '#f6f7f9',
  },
  muted: { color: '#666', textAlign: 'center' },
  errorTitle: { fontSize: 18, fontWeight: '700', color: '#b42318' },
  retry: {
    marginTop: 8,
    paddingHorizontal: 24,
    paddingVertical: 12,
    borderRadius: 10,
    backgroundColor: '#1f6feb',
  },
  retryLabel: { color: '#fff', fontWeight: '600' },
});

export default ProductScreen;
