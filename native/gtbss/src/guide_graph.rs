use std::{collections::VecDeque, f32::consts::TAU};

/// Packed x/y node centers in logical graph units. Edges are pairs of node indices.
pub(crate) fn layout(count: usize, edges: &[i32], radial: bool) -> Option<Vec<f32>> {
    if !(1..=512).contains(&count) || edges.len() > 4096 || edges.len() % 2 != 0 {
        return None;
    }
    let mut outgoing = vec![Vec::new(); count];
    let mut indegree = vec![0; count];
    for pair in edges.chunks_exact(2) {
        let (from, to) = (pair[0] as usize, pair[1] as usize);
        if from >= count || to >= count {
            return None;
        }
        if from != to {
            outgoing[from].push(to);
            indegree[to] += 1;
        }
    }
    let mut roots: Vec<_> = (0..count).filter(|&node| indegree[node] == 0).collect();
    let mut rank = vec![None; count];
    if radial {
        roots.extend(0..count);
        for root in roots {
            if rank[root].is_some() {
                continue;
            }
            // Keep separate trees legible by placing roots other than the first on a ring.
            rank[root] = Some(usize::from(rank.iter().any(Option::is_some)));
            let mut queue = VecDeque::from([root]);
            while let Some(node) = queue.pop_front() {
                for &child in &outgoing[node] {
                    if rank[child].is_none() {
                        rank[child] = rank[node].map(|level| level + 1);
                        queue.push_back(child);
                    }
                }
            }
        }
    } else {
        let mut queue: VecDeque<_> = roots.into();
        for seed in 0..count {
            while let Some(node) = queue.pop_front() {
                let level = rank[node].unwrap_or(0);
                rank[node] = Some(level);
                for &child in &outgoing[node] {
                    if indegree[child] > 0 {
                        indegree[child] -= 1;
                        rank[child] = Some(rank[child].unwrap_or(0).max(level + 1));
                        if indegree[child] == 0 {
                            queue.push_back(child);
                        }
                    }
                }
            }
            // A remaining incoming edge belongs to, or is downstream of, a cycle.
            if indegree[seed] != 0 {
                indegree[seed] = 0;
                queue.push_back(seed);
            }
        }
        while let Some(node) = queue.pop_front() {
            rank[node] = Some(rank[node].unwrap_or(0));
        }
    }
    let mut layers = vec![Vec::new(); count + 1];
    for (node, level) in rank.into_iter().enumerate() {
        layers[level.unwrap_or(0)].push(node);
    }
    let mut result = vec![0.0; count * 2];
    let mut previous_radius = 0.0_f32;
    for (level, layer) in layers
        .iter()
        .enumerate()
        .filter(|(_, layer)| !layer.is_empty())
    {
        let radius = if level == 0 {
            0.0
        } else {
            (previous_radius + 136.0).max(layer.len() as f32 * 136.0 / TAU)
        };
        for (index, &node) in layer.iter().enumerate() {
            let (x, y) = if radial {
                let theta = TAU * index as f32 / layer.len() as f32;
                (radius * theta.cos(), radius * theta.sin())
            } else {
                (
                    level as f32 * 190.0,
                    (index as f32 - (layer.len() - 1) as f32 * 0.5) * 59.0,
                )
            };
            result[node * 2] = x;
            result[node * 2 + 1] = y;
        }
        previous_radius = radius;
    }
    Some(result)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ranks_forks_and_merges() {
        let points = layout(5, &[0, 1, 0, 2, 1, 3, 2, 3, 3, 4], false).unwrap();
        assert_eq!(
            points,
            [0., 0., 190., -29.5, 190., 29.5, 380., 0., 570., 0.]
        );
    }

    #[test]
    fn radial_spacing_and_cycle_budget() {
        let points = layout(4, &[0, 1, 1, 2, 2, 0, 1, 3], true).unwrap();
        assert_eq!(&points[0..2], &[0., 0.]);
        assert!(points[2] > 0. && points[4] > points[2] && points[6] < 0.);
        assert!(
            layout(
                512,
                &(0..512)
                    .flat_map(|node| [node, (node + 1) % 512])
                    .collect::<Vec<_>>(),
                false
            )
            .is_some()
        );
        assert!(layout(1, &[0, -1], false).is_none());
        assert!(layout(1, &[0], false).is_none());
    }
}
