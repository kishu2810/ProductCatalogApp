import React, { memo, useState } from 'react';
import { Image, StyleSheet, Text, View } from 'react-native';
import { Product } from '../types';

interface Props {
  product: Pick<Product, 'title' | 'description' | 'price' | 'thumbnail'>;
}

const formatPrice = (price: number) => `$${price.toFixed(2)}`;

function ProductCardComponent({ product }: Props) {
  const [imageFailed, setImageFailed] = useState(false);

  return (
    <View style={styles.card}>
      {imageFailed || !product.thumbnail ? (
        <View style={[styles.thumbnail, styles.placeholder]}>
          <Text style={styles.placeholderText}>No image</Text>
        </View>
      ) : (
        <Image
          source={{ uri: product.thumbnail }}
          style={styles.thumbnail}
          resizeMode="contain"
          accessibilityLabel={`${product.title} thumbnail`}
          onError={() => setImageFailed(true)}
        />
      )}
      <View style={styles.body}>
        <Text style={styles.title}>{product.title}</Text>
        <Text style={styles.price}>{formatPrice(product.price)}</Text>
        <Text style={styles.description}>{product.description}</Text>
      </View>
    </View>
  );
}

export const ProductCard = memo(ProductCardComponent);

const styles = StyleSheet.create({
  card: {
    backgroundColor: '#fff',
    borderRadius: 12,
    overflow: 'hidden',
    shadowColor: '#000',
    shadowOpacity: 0.08,
    shadowRadius: 8,
    shadowOffset: { width: 0, height: 2 },
    elevation: 3,
  },
  thumbnail: { width: '100%', height: 240, backgroundColor: '#f2f3f5' },
  placeholder: { alignItems: 'center', justifyContent: 'center' },
  placeholderText: { color: '#8a8f98' },
  body: { padding: 16, gap: 8 },
  title: { fontSize: 20, fontWeight: '700', color: '#111' },
  price: { fontSize: 18, fontWeight: '600', color: '#1a7f37' },
  description: { fontSize: 15, lineHeight: 22, color: '#444' },
});

export default ProductCard;
