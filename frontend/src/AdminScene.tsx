import { useEffect, useRef } from 'react';
import * as THREE from 'three';

export default function AdminScene() {
  const containerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) {
      return;
    }
    const canvas = document.createElement('canvas');
    container.appendChild(canvas);

    if (typeof window === 'undefined' || !('WebGLRenderingContext' in window)) {
      container.removeChild(canvas);
      return;
    }
    let renderer: THREE.WebGLRenderer | null = null;
    try {
      renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true });
    } catch {
      container.removeChild(canvas);
      return;
    }
    if (!renderer || !renderer.getContext()) {
      renderer?.dispose();
      container.removeChild(canvas);
      return;
    }
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    renderer.setSize(container.clientWidth || 320, container.clientHeight || 160);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(45, (container.clientWidth || 320) / (container.clientHeight || 160), 0.1, 100);
    camera.position.z = 4;

    const geometry = new THREE.TorusKnotGeometry(1, 0.3, 120, 16);
    const material = new THREE.MeshStandardMaterial({
      color: 0x10b981,
      metalness: 0.4,
      roughness: 0.35,
    });
    const mesh = new THREE.Mesh(geometry, material);
    scene.add(mesh);

    const light = new THREE.DirectionalLight(0xffffff, 1.2);
    light.position.set(2, 2, 3);
    scene.add(light);
    scene.add(new THREE.AmbientLight(0xffffff, 0.4));

    let frame = 0;
    let running = true;
    const animate = () => {
      if (!running) {
        return;
      }
      mesh.rotation.x += 0.006;
      mesh.rotation.y += 0.01;
      renderer?.render(scene, camera);
      frame = requestAnimationFrame(animate);
    };
    animate();

    const handleResize = () => {
      if (!container || !renderer) {
        return;
      }
      const width = container.clientWidth || 320;
      const height = container.clientHeight || 160;
      renderer.setSize(width, height);
      camera.aspect = width / height;
      camera.updateProjectionMatrix();
    };
    window.addEventListener('resize', handleResize);

    return () => {
      running = false;
      cancelAnimationFrame(frame);
      window.removeEventListener('resize', handleResize);
      geometry.dispose();
      material.dispose();
      renderer?.dispose();
      if (canvas.parentNode === container) {
        container.removeChild(canvas);
      }
    };
  }, []);

  return <div ref={containerRef} className="admin-scene" aria-hidden="true" />;
}